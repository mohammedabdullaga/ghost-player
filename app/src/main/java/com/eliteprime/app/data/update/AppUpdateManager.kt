package com.eliteprime.app.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.domain.model.AppUpdateConfig
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Proxy
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed class UpdateState {
    object Idle : UpdateState()
    data class Downloading(val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : UpdateState()
    object VerifyingChecksum : UpdateState()
    object PermissionRequired : UpdateState()
    data class ReadyToInstall(val apkFile: File) : UpdateState()
    data class Error(val message: String, val failureCount: Int = 1) : UpdateState()
}

/**
 * Handles Over-The-Air (OTA) APK updates driven by the MeeM TV Control Panel
 * (`meem_control/public_config`), including GitHub Releases asset links (`302` redirects to
 * `objects.githubusercontent.com`), permission-first UX, cached-APK reuse across process restarts,
 * ZIP/APK header + Android `PackageManager` archive validation, optional SHA-256 verification,
 * consecutive-failure escape hatch (ignore broken version), and FileProvider installation.
 */
@Singleton
class AppUpdateManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    companion object {
        private const val TAG = "AppUpdateManager"
        private const val PREFS_NAME = "meem_ota_update_prefs"
        private const val KEY_DOWNLOADED_VERSION_CODE = "downloaded_version_code"
        private const val KEY_DOWNLOADED_APK_URL = "downloaded_apk_url"
        private const val KEY_DOWNLOADED_APK_SIZE = "downloaded_apk_size"
        private const val KEY_AWAITING_PERMISSION = "awaiting_install_permission"
        private const val KEY_IGNORED_VERSION_CODE = "ignored_version_code"

        private const val APK_FILE_NAME = "meem_update.apk"
        private const val TEMP_APK_FILE_NAME = "meem_update.apk.part"

        private const val PROGRESS_EMIT_INTERVAL_MS = 150L
        private const val MIN_VALID_APK_BYTES = 1024L * 100L // 100 KB minimum sanity floor
        const val IGNORE_ESCAPE_FAILURE_THRESHOLD = 2

        internal fun isValidZipApkHeader(firstFourBytes: ByteArray): Boolean {
            if (firstFourBytes.size < 4) return false
            // Standard ZIP/APK local file header signature: 'P', 'K', 0x03, 0x04
            return firstFourBytes[0] == 0x50.toByte() &&
                firstFourBytes[1] == 0x4B.toByte() &&
                firstFourBytes[2] == 0x03.toByte() &&
                firstFourBytes[3] == 0x04.toByte()
        }

        internal fun isLikelyHtmlResponse(contentType: String?, firstBytes: ByteArray): Boolean {
            if (contentType?.contains("text/html", ignoreCase = true) == true) return true
            val prefix = runCatching { String(firstBytes, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT) }.getOrDefault("")
            return prefix.startsWith("<!doctype") || prefix.startsWith("<html")
        }

        internal fun isCachedMetadataMatching(
            savedVersionCode: Int,
            savedUrl: String?,
            savedSize: Long,
            actualFileSize: Long,
            targetVersionCode: Int,
            targetUrl: String
        ): Boolean {
            if (savedVersionCode <= 0 || savedVersionCode != targetVersionCode) return false
            if (savedUrl.isNullOrBlank() || !savedUrl.equals(targetUrl.trim(), ignoreCase = false)) return false
            if (savedSize < MIN_VALID_APK_BYTES || actualFileSize != savedSize) return false
            return true
        }

        /**
         * Validates parsed Android APK archive metadata before launching the system installer.
         * Returns `null` when valid, or a user-facing error message when invalid.
         */
        internal fun validateArchiveMetadata(
            archivePackageName: String?,
            archiveVersionCode: Long?,
            expectedPackageName: String,
            installedVersionCode: Int
        ): String? {
            if (archivePackageName.isNullOrBlank() || archiveVersionCode == null) {
                return "Downloaded APK is corrupted or unreadable. Tap Retry to download a fresh copy."
            }
            if (archivePackageName != expectedPackageName) {
                return "Downloaded APK package ($archivePackageName) does not match this app ($expectedPackageName)."
            }
            if (archiveVersionCode < installedVersionCode.toLong()) {
                return "Downloaded APK (build $archiveVersionCode) is older than the installed version (build $installedVersionCode)."
            }
            return null
        }

        internal fun shouldAllowIgnoreEscapeHatch(isForced: Boolean, failureCount: Int): Boolean {
            return !isForced || failureCount >= IGNORE_ESCAPE_FAILURE_THRESHOLD
        }
    }

    private fun ts(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Dedicated direct (NO_PROXY) download client with redirect support for GitHub Releases
     * (`github.com/.../releases/download/...` -> `objects.githubusercontent.com`) and generous
     * timeouts for large universal APKs.
     */
    private val otaDownloadClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.MINUTES)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.MINUTES)
            .build()
    }

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    @Volatile
    private var pendingApkFile: File? = null

    @Volatile
    private var pendingUpdateConfig: AppUpdateConfig? = null

    @Volatile
    private var failureTrackedVersionCode: Int = -1

    @Volatile
    private var consecutiveFailures: Int = 0

    init {
        managerScope.launch {
            cleanupInstalledCachedApk()
        }
    }

    fun resetState() {
        _updateState.value = UpdateState.Idle
        pendingApkFile = null
        pendingUpdateConfig = null
        prefs.edit { putBoolean(KEY_AWAITING_PERMISSION, false) }
    }

    fun isVersionIgnored(versionCode: Int): Boolean {
        if (versionCode <= 0) return false
        return prefs.getInt(KEY_IGNORED_VERSION_CODE, -1) == versionCode
    }

    fun ignoreVersion(versionCode: Int) {
        if (versionCode <= 0) return
        Log.w(TAG, "[${ts()}] User ignored broken/skipped OTA versionCode=$versionCode")
        prefs.edit {
            putInt(KEY_IGNORED_VERSION_CODE, versionCode)
            putBoolean(KEY_AWAITING_PERMISSION, false)
        }
        deleteCachedApkFiles()
        consecutiveFailures = 0
        failureTrackedVersionCode = -1
        resetState()
    }

    fun clearIgnoredVersion() {
        prefs.edit { remove(KEY_IGNORED_VERSION_CODE) }
        consecutiveFailures = 0
        failureTrackedVersionCode = -1
    }

    /**
     * Resumes a pending update automatically after a cold start when Android 11+ killed the app
     * process right after toggling "Install unknown apps".
     */
    fun resumePendingUpdateAfterRestart(updateConfig: AppUpdateConfig) {
        if (_updateState.value !is UpdateState.Idle) return
        val wasAwaitingPermission = prefs.getBoolean(KEY_AWAITING_PERMISSION, false)
        if (!wasAwaitingPermission || !canRequestPackageInstalls()) return

        Log.i(TAG, "[${ts()}] Resuming pending OTA update after process restart (permission now granted).")
        prefs.edit { putBoolean(KEY_AWAITING_PERMISSION, false) }
        managerScope.launch {
            downloadAndInstall(updateConfig, forceFreshDownload = false)
        }
    }

    suspend fun downloadAndInstall(
        updateConfig: AppUpdateConfig,
        forceFreshDownload: Boolean = false
    ) = withContext(Dispatchers.IO) {
        val targetVersionCode = updateConfig.resolvedVersionCode
        if (failureTrackedVersionCode != targetVersionCode) {
            failureTrackedVersionCode = targetVersionCode
            consecutiveFailures = 0
        }

        val apkUrl = updateConfig.resolvedApkUrl.trim()
        if (apkUrl.isBlank() || !apkUrl.startsWith("https://", ignoreCase = true)) {
            emitFailure("Invalid APK download URL (must be a direct https:// .apk link)")
            return@withContext
        }

        pendingUpdateConfig = updateConfig
        val finalApkFile = File(context.cacheDir, APK_FILE_NAME)
        val tempApkFile = File(context.cacheDir, TEMP_APK_FILE_NAME)

        if (forceFreshDownload) {
            deleteCachedApkFiles()
        }

        // 1. Check "Install unknown apps" permission BEFORE downloading 60+ MB
        if (!canRequestPackageInstalls()) {
            Log.w(TAG, "[${ts()}] Install permission not yet granted — requesting permission before downloading.")
            prefs.edit { putBoolean(KEY_AWAITING_PERMISSION, true) }
            if (!forceFreshDownload && isReusableCachedApk(finalApkFile, updateConfig)) {
                pendingApkFile = finalApkFile
            }
            _updateState.value = UpdateState.PermissionRequired
            return@withContext
        }

        prefs.edit { putBoolean(KEY_AWAITING_PERMISSION, false) }

        // 2. Reuse already-downloaded valid APK if it matches this exact versionCode + URL
        if (!forceFreshDownload && isReusableCachedApk(finalApkFile, updateConfig)) {
            Log.i(TAG, "[${ts()}] Reusing cached valid APK (${finalApkFile.length()} bytes) for versionCode=$targetVersionCode")
            pendingApkFile = finalApkFile
            proceedToInstall(finalApkFile)
            return@withContext
        }

        deleteCachedApkFiles()

        try {
            Log.i(TAG, "[${ts()}] Starting OTA APK download (fresh=$forceFreshDownload) from: $apkUrl")
            _updateState.value = UpdateState.Downloading(0f, 0L, -1L)

            val safeAgentName = com.eliteprime.app.domain.model.BrandConfig.currentAppName
                .replace(Regex("[^A-Za-z0-9._-]"), "-")
                .trim('-')
                .ifBlank { "IPTV-App" }
            val request = Request.Builder()
                .url(apkUrl)
                .get()
                .header("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                .header("User-Agent", "$safeAgentName-Updater/1.0")
                .build()

            otaDownloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val errorMsg = "Download failed (HTTP ${response.code}). Verify the GitHub Release asset link is public and valid."
                    Log.e(TAG, errorMsg)
                    emitFailure(errorMsg)
                    return@withContext
                }

                val contentType = response.header("Content-Type")
                val body = response.body ?: run {
                    emitFailure("Empty response body from update server.")
                    return@withContext
                }

                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastEmitAtMs = 0L

                body.byteStream().use { inputStream ->
                    FileOutputStream(tempApkFile).use { outputStream ->
                        val buffer = ByteArray(32 * 1024)
                        var bytesRead: Int
                        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                            outputStream.write(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead

                            val now = SystemClock.elapsedRealtime()
                            if (now - lastEmitAtMs >= PROGRESS_EMIT_INTERVAL_MS || (totalBytes > 0 && downloadedBytes >= totalBytes)) {
                                lastEmitAtMs = now
                                val progress = if (totalBytes > 0) {
                                    (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    -1f
                                }
                                _updateState.value = UpdateState.Downloading(progress, downloadedBytes, totalBytes)
                            }
                        }
                        outputStream.flush()
                    }
                }

                Log.i(TAG, "[${ts()}] Download complete ($downloadedBytes bytes, contentType=$contentType). Verifying APK package...")
                _updateState.value = UpdateState.VerifyingChecksum

                // Verify ZIP/APK magic header (catches HTML release pages or truncated responses)
                val headerBytes = ByteArray(16)
                val readHeader = FileInputStream(tempApkFile).use { it.read(headerBytes) }
                val actualHeader = if (readHeader > 0) headerBytes.copyOf(readHeader) else ByteArray(0)

                if (isLikelyHtmlResponse(contentType, actualHeader) ||
                    !isValidZipApkHeader(actualHeader) ||
                    downloadedBytes < MIN_VALID_APK_BYTES
                ) {
                    tempApkFile.delete()
                    val msg = "Downloaded file is not a valid APK. Make sure the Control Panel URL is the direct GitHub Release asset link (…/releases/download/…/app.apk)."
                    Log.e(TAG, "[${ts()}] $msg (size=$downloadedBytes, contentType=$contentType)")
                    emitFailure(msg)
                    return@withContext
                }

                // Verify APK structure, packageName, and versionCode via Android PackageManager
                val archiveError = verifyApkWithPackageManager(tempApkFile)
                if (archiveError != null) {
                    tempApkFile.delete()
                    Log.e(TAG, "[${ts()}] PackageManager archive verification failed: $archiveError")
                    emitFailure(archiveError)
                    return@withContext
                }

                // Optional SHA-256 verification when provided
                val expectedSha256 = updateConfig.sha256?.trim()
                if (!expectedSha256.isNullOrBlank()) {
                    val computedHash = calculateSha256(tempApkFile)
                    Log.i(TAG, "[${ts()}] SHA-256 Check -> Expected: $expectedSha256 | Computed: $computedHash")
                    if (!computedHash.equals(expectedSha256, ignoreCase = true)) {
                        tempApkFile.delete()
                        FirebaseCrashlytics.getInstance().log("AppUpdate SHA-256 mismatch: expected=$expectedSha256, computed=$computedHash")
                        emitFailure("Download verification failed: SHA-256 checksum mismatch. Please retry.")
                        return@withContext
                    }
                }

                if (!tempApkFile.renameTo(finalApkFile)) {
                    tempApkFile.copyTo(finalApkFile, overwrite = true)
                    tempApkFile.delete()
                }

                // Persist metadata so we can reuse this exact APK if the process restarts before install
                prefs.edit {
                    putInt(KEY_DOWNLOADED_VERSION_CODE, targetVersionCode)
                    putString(KEY_DOWNLOADED_APK_URL, apkUrl)
                    putLong(KEY_DOWNLOADED_APK_SIZE, finalApkFile.length())
                    putBoolean(KEY_AWAITING_PERMISSION, false)
                }
            }

            pendingApkFile = finalApkFile
            proceedToInstall(finalApkFile)
        } catch (ce: CancellationException) {
            tempApkFile.delete()
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "[${ts()}] Error downloading update: ${e.message}", e)
            FirebaseCrashlytics.getInstance().recordException(e)
            tempApkFile.delete()
            emitFailure("Download error: ${e.message ?: "Network interrupted"}")
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canInstall = context.packageManager.canRequestPackageInstalls()
            Log.d(TAG, "[${ts()}] canRequestPackageInstalls() = $canInstall")
            canInstall
        } else {
            true
        }
    }

    fun requestInstallPermission() {
        prefs.edit { putBoolean(KEY_AWAITING_PERMISSION, true) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            Log.i(TAG, "[${ts()}] Launching Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES for ${context.packageName}")
            runCatching {
                context.startActivity(intent)
            }.onFailure { e ->
                Log.e(TAG, "Failed opening install permission settings: ${e.message}", e)
                val activeAppName = com.eliteprime.app.domain.model.BrandConfig.currentAppName
                emitFailure("Unable to open Install Unknown Apps settings automatically. Enable it for $activeAppName in Android Settings and tap Retry.")
            }
        }
    }

    fun proceedToInstall(apkFile: File? = pendingApkFile) {
        val file = apkFile ?: run {
            Log.e(TAG, "[${ts()}] No APK file pending installation")
            return
        }
        if (!file.exists()) {
            clearCachedApkMetadata()
            emitFailure("Downloaded APK file is no longer available. Please retry download.")
            return
        }

        if (!canRequestPackageInstalls()) {
            Log.w(TAG, "[${ts()}] Permission required: canRequestPackageInstalls() is false")
            prefs.edit { putBoolean(KEY_AWAITING_PERMISSION, true) }
            _updateState.value = UpdateState.PermissionRequired
            return
        }

        Log.i(TAG, "[${ts()}] Permission granted. Launching system package installer for ${file.name}")
        _updateState.value = UpdateState.ReadyToInstall(file)
        triggerPackageInstaller(file)
    }

    fun recheckPermissionOnResume() {
        if (_updateState.value !is UpdateState.PermissionRequired) return
        if (!canRequestPackageInstalls()) return

        prefs.edit { putBoolean(KEY_AWAITING_PERMISSION, false) }
        val file = pendingApkFile
        val cfg = pendingUpdateConfig
        when {
            file != null && file.exists() -> {
                Log.i(TAG, "[${ts()}] Install permission granted on resume — launching installer for cached APK.")
                proceedToInstall(file)
            }
            cfg != null -> {
                Log.i(TAG, "[${ts()}] Install permission granted on resume — starting download now.")
                managerScope.launch {
                    downloadAndInstall(cfg, forceFreshDownload = false)
                }
            }
        }
    }

    private fun emitFailure(message: String) {
        consecutiveFailures += 1
        _updateState.value = UpdateState.Error(message = message, failureCount = consecutiveFailures)
    }

    private fun verifyApkWithPackageManager(apkFile: File): String? {
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
        }.getOrNull()

        val archiveVersionCode = archiveInfo?.let { PackageInfoCompat.getLongVersionCode(it) }
        return validateArchiveMetadata(
            archivePackageName = archiveInfo?.packageName,
            archiveVersionCode = archiveVersionCode,
            expectedPackageName = context.packageName,
            installedVersionCode = BuildConfig.VERSION_CODE
        )
    }

    private fun isReusableCachedApk(file: File, updateConfig: AppUpdateConfig): Boolean {
        if (!file.exists()) return false
        val savedVersion = prefs.getInt(KEY_DOWNLOADED_VERSION_CODE, -1)
        val savedUrl = prefs.getString(KEY_DOWNLOADED_APK_URL, null)
        val savedSize = prefs.getLong(KEY_DOWNLOADED_APK_SIZE, -1L)
        if (!isCachedMetadataMatching(
                savedVersionCode = savedVersion,
                savedUrl = savedUrl,
                savedSize = savedSize,
                actualFileSize = file.length(),
                targetVersionCode = updateConfig.resolvedVersionCode,
                targetUrl = updateConfig.resolvedApkUrl
            )
        ) {
            return false
        }

        val header = ByteArray(4)
        val read = runCatching { FileInputStream(file).use { it.read(header) } }.getOrDefault(0)
        if (read < 4 || !isValidZipApkHeader(header)) return false

        if (verifyApkWithPackageManager(file) != null) return false

        val expectedSha256 = updateConfig.sha256?.trim()
        if (!expectedSha256.isNullOrBlank()) {
            val actualSha256 = runCatching { calculateSha256(file) }.getOrNull() ?: return false
            if (!actualSha256.equals(expectedSha256, ignoreCase = true)) return false
        }
        return true
    }

    private fun cleanupInstalledCachedApk() {
        val savedVersion = prefs.getInt(KEY_DOWNLOADED_VERSION_CODE, -1)
        if (savedVersion > 0 && BuildConfig.VERSION_CODE >= savedVersion) {
            deleteCachedApkFiles()
            Log.d(TAG, "[${ts()}] Cleaned up cached update APK for already-installed versionCode=$savedVersion")
        }
        val ignoredVersion = prefs.getInt(KEY_IGNORED_VERSION_CODE, -1)
        if (ignoredVersion > 0 && BuildConfig.VERSION_CODE >= ignoredVersion) {
            prefs.edit { remove(KEY_IGNORED_VERSION_CODE) }
        }
    }

    private fun deleteCachedApkFiles() {
        runCatching { File(context.cacheDir, APK_FILE_NAME).takeIf { it.exists() }?.delete() }
        runCatching { File(context.cacheDir, TEMP_APK_FILE_NAME).takeIf { it.exists() }?.delete() }
        clearCachedApkMetadata()
    }

    private fun clearCachedApkMetadata() {
        prefs.edit {
            remove(KEY_DOWNLOADED_VERSION_CODE)
            remove(KEY_DOWNLOADED_APK_URL)
            remove(KEY_DOWNLOADED_APK_SIZE)
        }
    }

    private fun triggerPackageInstaller(apkFile: File) {
        try {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            Log.i(TAG, "[${ts()}] Firing package installer intent for URI: $apkUri")
            context.startActivity(installIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch package installer: ${e.message}", e)
            FirebaseCrashlytics.getInstance().recordException(e)
            emitFailure("Failed to launch package installer: ${e.message}")
        }
    }

    private fun calculateSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { inputStream ->
            val buffer = ByteArray(16 * 1024)
            var bytesRead: Int
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
