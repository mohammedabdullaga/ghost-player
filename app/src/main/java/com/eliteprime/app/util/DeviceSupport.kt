package com.eliteprime.app.util

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Volatile
private var cachedIsTelevisionDevice: Boolean? = null

@Volatile
private var cachedIsLowEndDevice: Boolean? = null

fun Context.isTelevisionDevice(): Boolean {
    cachedIsTelevisionDevice?.let { return it }

    val appContext = applicationContext ?: this
    val pm = appContext.packageManager
    @Suppress("DEPRECATION")
    val hasLegacyTvFeature = pm.hasSystemFeature(PackageManager.FEATURE_TELEVISION)
    val uiModeManager = appContext.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
    val configUiMode = resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    val screenWidthDp = resources.configuration.screenWidthDp
        .takeIf { it > 0 }
        ?: appContext.resources.configuration.screenWidthDp

    val resolved = when {
        pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) -> true
        pm.hasSystemFeature("android.software.leanback_only") -> true
        hasLegacyTvFeature -> true
        pm.hasSystemFeature("amazon.hardware.fire_tv") -> true
        uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION -> true
        configUiMode == Configuration.UI_MODE_TYPE_TELEVISION -> true
        else -> !pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) && screenWidthDp >= 900
    }
    if (resolved || screenWidthDp > 0) {
        cachedIsTelevisionDevice = resolved
    }
    return resolved
}

@Composable
fun rememberIsTelevisionDevice(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.isTelevisionDevice() }
}

fun Context.isLowEndDevice(): Boolean {
    cachedIsLowEndDevice?.let { return it }

    val appContext = applicationContext ?: this
    val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val resolved = if (activityManager?.isLowRamDevice == true) {
        true
    } else {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamGb = memInfo.totalMem.toDouble() / (1024 * 1024 * 1024)
        totalRamGb < 2.5 || Runtime.getRuntime().availableProcessors() <= 4
    }
    cachedIsLowEndDevice = resolved
    return resolved
}

@Composable
fun rememberIsLowEndDevice(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.isLowEndDevice() }
}
