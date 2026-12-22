package com.eliteprime.app.data.update

import com.eliteprime.app.domain.model.ControlPlaneConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun `isValidZipApkHeader accepts valid APK ZIP signature and rejects HTML or truncated bytes`() {
        val validApkHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00)
        val htmlHeader = "<!DOCTYPE html><html>".toByteArray(Charsets.UTF_8)
        val tooShort = byteArrayOf(0x50, 0x4B)

        assertTrue(AppUpdateManager.isValidZipApkHeader(validApkHeader))
        assertFalse(AppUpdateManager.isValidZipApkHeader(htmlHeader))
        assertFalse(AppUpdateManager.isValidZipApkHeader(tooShort))
    }

    @Test
    fun `isLikelyHtmlResponse detects GitHub webpage responses`() {
        val htmlBytes = "  <!doctype html>\n<html>".toByteArray(Charsets.UTF_8)
        val binaryApkBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x00)

        assertTrue(AppUpdateManager.isLikelyHtmlResponse("text/html; charset=utf-8", binaryApkBytes))
        assertTrue(AppUpdateManager.isLikelyHtmlResponse("application/octet-stream", htmlBytes))
        assertFalse(AppUpdateManager.isLikelyHtmlResponse("application/octet-stream", binaryApkBytes))
        assertFalse(AppUpdateManager.isLikelyHtmlResponse("application/vnd.android.package-archive", binaryApkBytes))
    }

    @Test
    fun `ControlPlaneConfig builds valid OTA update from GitHub Releases direct APK link`() {
        val ghUrl = "https://github.com/example/meem-tv/releases/download/v3.5/app-universal-release.apk"
        val cfg = ControlPlaneConfig(
            minSupportedVersionCode = 34,
            latestVersionCode = 35,
            forceUpdate = false,
            releaseNotes = "Added Cloud Sync & Marquee Bar",
            apkDownloadUrl = ghUrl
        )

        val updateFor34 = cfg.toAppUpdateConfigOrNull(currentVersionCode = 34)
        assertNotNull(updateFor34)
        assertEquals(35, updateFor34!!.resolvedVersionCode)
        assertEquals(ghUrl, updateFor34.resolvedApkUrl)
        assertFalse(updateFor34.force_update)

        // Already on 35 -> no update dialog
        assertNull(cfg.toAppUpdateConfigOrNull(currentVersionCode = 35))

        // Below minSupportedVersionCode -> forced update
        val forcedFor33 = cfg.toAppUpdateConfigOrNull(currentVersionCode = 33)
        assertNotNull(forcedFor33)
        assertTrue(forcedFor33!!.force_update)
    }

    @Test
    fun `isCachedMetadataMatching reuses APK only when versionCode, URL, and size all match`() {
        val url = "https://github.com/example/meem-tv/releases/download/v3.5/meem-tv-v3.5-universal.apk"
        val size = 65_700_000L

        assertTrue(
            AppUpdateManager.isCachedMetadataMatching(
                savedVersionCode = 35,
                savedUrl = url,
                savedSize = size,
                actualFileSize = size,
                targetVersionCode = 35,
                targetUrl = url
            )
        )
        // Different versionCode -> do not reuse
        assertFalse(
            AppUpdateManager.isCachedMetadataMatching(
                savedVersionCode = 35,
                savedUrl = url,
                savedSize = size,
                actualFileSize = size,
                targetVersionCode = 36,
                targetUrl = url
            )
        )
        // Truncated/corrupted file size -> do not reuse
        assertFalse(
            AppUpdateManager.isCachedMetadataMatching(
                savedVersionCode = 35,
                savedUrl = url,
                savedSize = size,
                actualFileSize = size - 1024L,
                targetVersionCode = 35,
                targetUrl = url
            )
        )
    }

    @Test
    fun `validateArchiveMetadata rejects corrupted, mismatched package, or downgrade APKs`() {
        assertNull(
            AppUpdateManager.validateArchiveMetadata(
                archivePackageName = "meem.tv",
                archiveVersionCode = 35L,
                expectedPackageName = "meem.tv",
                installedVersionCode = 34
            )
        )
        assertNotNull(
            AppUpdateManager.validateArchiveMetadata(
                archivePackageName = null,
                archiveVersionCode = null,
                expectedPackageName = "meem.tv",
                installedVersionCode = 34
            )
        )
        assertNotNull(
            AppUpdateManager.validateArchiveMetadata(
                archivePackageName = "com.other.app",
                archiveVersionCode = 35L,
                expectedPackageName = "meem.tv",
                installedVersionCode = 34
            )
        )
        assertNotNull(
            AppUpdateManager.validateArchiveMetadata(
                archivePackageName = "meem.tv",
                archiveVersionCode = 33L,
                expectedPackageName = "meem.tv",
                installedVersionCode = 34
            )
        )
    }

    @Test
    fun `shouldAllowIgnoreEscapeHatch unlocks ignore after 2 consecutive failures even when forced`() {
        assertTrue(AppUpdateManager.shouldAllowIgnoreEscapeHatch(isForced = false, failureCount = 1))
        assertFalse(AppUpdateManager.shouldAllowIgnoreEscapeHatch(isForced = true, failureCount = 1))
        assertTrue(AppUpdateManager.shouldAllowIgnoreEscapeHatch(isForced = true, failureCount = 2))
        assertTrue(AppUpdateManager.shouldAllowIgnoreEscapeHatch(isForced = true, failureCount = 3))
    }
}
