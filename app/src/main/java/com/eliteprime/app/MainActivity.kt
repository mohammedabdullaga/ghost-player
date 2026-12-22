package com.eliteprime.app

import android.R
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.Rational
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.config.ControlPlaneRepository
import com.eliteprime.app.data.local.entity.XtreamAccount
import com.eliteprime.app.data.local.entity.XtreamAccount_
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.UserCloudSyncRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.data.update.AppUpdateManager
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.MainShell
import com.eliteprime.app.ui.components.AppUpdateDialog
import com.eliteprime.app.ui.components.ControlPlaneAnnouncementBanner
import com.eliteprime.app.ui.components.ControlPlaneMaintenanceOverlay
import com.eliteprime.app.ui.theme.LocalControlPlaneConfig
import com.eliteprime.app.ui.tv.TvMainShell
import com.eliteprime.app.ui.theme.MeemTheme
import com.eliteprime.app.util.DeviceRenderProfile
import com.eliteprime.app.util.LocalRenderTier
import com.eliteprime.app.util.isTelevisionDevice
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.AndroidEntryPoint
import io.objectbox.BoxStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var boxStore: BoxStore
    @Inject lateinit var globalPlayerState: GlobalPlayerState
    @Inject lateinit var playerEngine: PlayerEngine
    @Inject lateinit var preferenceRepository: PreferenceRepository
    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var controlPlaneRepository: ControlPlaneRepository
    @Inject lateinit var appUpdateManager: AppUpdateManager
    @Inject lateinit var xtreamRepository: XtreamRepository
    @Inject lateinit var userCloudSyncRepository: UserCloudSyncRepository

    private val _pictureInPictureModeFlow = MutableStateFlow(false)
    val pictureInPictureModeFlow: StateFlow<Boolean> = _pictureInPictureModeFlow.asStateFlow()

    private var pipAspectRatio: Rational? = null
    private var pipEnabled: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Resolve orientation immediately after Hilt injection
        val isTv = isTelevisionDevice()
        val accountBox = boxStore.boxFor(XtreamAccount::class.java)
        val hasActiveAccount = runCatching {
            accountBox.query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() } != null
        }.getOrDefault(false)

        if (isTv) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            if (!hasActiveAccount) {
                // Login page on mobile is always strictly portrait
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                preferenceRepository.setPreferredOrientation("PORTRAIT")
            } else {
                val savedOrientation = preferenceRepository.preferredOrientation.value
                requestedOrientation = if (savedOrientation == "LANDSCAPE") {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                }
            }
        }

        FirebaseCrashlytics.getInstance().log("MainActivity onCreate started")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = "android.permission.POST_NOTIFICATIONS"
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(permission), 101)
            }
        }

        preferenceRepository.applySavedLocale()
        
        DeviceRenderProfile.initialize(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyImmersiveMode()

        val startDest = if (hasActiveAccount) "home" else "login"

        _pictureInPictureModeFlow.value = isInPictureInPictureMode

        setContent {
            val isTv = isTelevisionDevice()

            // Run host enforcement strictly in the background after the first frame settles
            // so cold boot enters Home immediately instead of blocking behind a splash spinner.
            LaunchedEffect(Unit) {
                if (!hasActiveAccount) {
                    // On Login screen, force-fetch latest Control Panel notice immediately so outage messages appear right away
                    controlPlaneRepository.triggerBackgroundRefresh(force = true)
                }
                if (hasActiveAccount) {
                    userCloudSyncRepository.triggerLaunchSync()
                    delay(400)
                    runCatching {
                        xtreamRepository.enforceLatestConfigHostAndSync()
                    }.onFailure { e ->
                        FirebaseCrashlytics.getInstance().recordException(e)
                    }
                }
            }

            val renderTier = DeviceRenderProfile.getTier()
            val controlConfig by controlPlaneRepository.config.collectAsState()
            val availableUpdate by configRepository.availableUpdate.collectAsState()
            val playerMode by globalPlayerState.mode.collectAsState()
            val scope = rememberCoroutineScope()
            var dismissedBannerText by remember { mutableStateOf<String?>(null) }
            var isRetryingMaintenance by remember { mutableStateOf(false) }

            LaunchedEffect(controlConfig) {
                configRepository.syncControlPlaneUpdate(controlConfig)
            }

            CompositionLocalProvider(
                LocalRenderTier provides renderTier,
                LocalControlPlaneConfig provides controlConfig
            ) {
                MeemTheme(controlPlaneConfig = controlConfig) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (!controlConfig.maintenanceMode &&
                                controlConfig.announcementBanner.isNotBlank() &&
                                dismissedBannerText != controlConfig.announcementBanner &&
                                playerMode != PlayerViewMode.FULLSCREEN
                            ) {
                                ControlPlaneAnnouncementBanner(
                                    message = controlConfig.announcementBanner,
                                    accentColor = Color(controlConfig.primaryAccentColorArgb() ?: 0xFF00D2C4L),
                                    surfaceColor = Color(controlConfig.surfaceColorArgb() ?: 0xFF0A1628L),
                                    isTv = isTv,
                                    onDismiss = { dismissedBannerText = controlConfig.announcementBanner }
                                )
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                if (isTv) {
                                    TvMainShell(
                                        playerEngine = playerEngine,
                                        globalPlayerState = globalPlayerState,
                                        startDestination = startDest
                                    )
                                } else {
                                    MainShell(
                                        playerEngine = playerEngine,
                                        globalPlayerState = globalPlayerState,
                                        preferenceRepository = preferenceRepository,
                                        startDestination = startDest
                                    )
                                }
                            }
                        }

                        if (controlConfig.maintenanceMode) {
                            ControlPlaneMaintenanceOverlay(
                                config = controlConfig,
                                isRetrying = isRetryingMaintenance,
                                isTv = isTv,
                                onRetry = {
                                    if (!isRetryingMaintenance) {
                                        isRetryingMaintenance = true
                                        scope.launch {
                                            try {
                                                val refreshed = controlPlaneRepository.refresh(force = true)
                                                configRepository.syncControlPlaneUpdate(refreshed)
                                            } finally {
                                                isRetryingMaintenance = false
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        val updateToShow = availableUpdate
                        if (!controlConfig.maintenanceMode && updateToShow != null) {
                            AppUpdateDialog(
                                updateConfig = updateToShow,
                                appUpdateManager = appUpdateManager,
                                onDismissRequest = { configRepository.dismissUpdateForSession() },
                                onIgnoreVersion = { versionCode -> configRepository.ignoreUpdateVersion(versionCode) }
                            )
                        }
                    }
                }
            }
        }
    }

    fun restartApp() {
        val intent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        finishAffinity()
        startActivity(intent)
    }

    fun applyImmersiveMode() {
        try {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.setBackgroundDrawableResource(R.color.black)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onPause() {
        super.onPause()
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        Log.i("MainActivity", "[$ts] [Lifecycle] MainActivity onPause() - App backgrounded")
        if (!isInPictureInPictureMode) {
            try {
                playerEngine.pause()
                globalPlayerState.activeEngine.value?.pause()
            } catch (e: Exception) {
                Log.e("MainActivity", "Error pausing player on pause", e)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        Log.i("MainActivity", "[$ts] [Lifecycle] MainActivity onResume() - App foregrounded")
        applyImmersiveMode()
        // Resume pending OTA APK installation immediately if user just granted Install Unknown Apps permission
        appUpdateManager.recheckPermissionOnResume()
        // Ensure keyboard is hidden on resume
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
    }

    override fun onStop() {
        super.onStop()
        userCloudSyncRepository.flushPendingChangesToCloud()
        if (!isInPictureInPictureMode) {
            try {
                playerEngine.pause()
                globalPlayerState.activeEngine.value?.pause()
            } catch (e: Exception) {
                Log.e("MainActivity", "Error pausing player on stop", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            playerEngine.stop()
            playerEngine.clearRenderBinding()
            globalPlayerState.hide()
        } catch (e: Exception) {
            Log.e("MainActivity", "Error stopping player on destroy", e)
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveMode()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // TV devices do not support PiP — skip entirely.
        if (isTelevisionDevice()) return
        if (pipEnabled && globalPlayerState.activeEngine.value != null && globalPlayerState.mode.value == PlayerViewMode.FULLSCREEN) {
            enterPlayerPictureInPictureMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _pictureInPictureModeFlow.value = isInPictureInPictureMode
    }

    fun updatePipState(enabled: Boolean, width: Int, height: Int) {
        this.pipEnabled = enabled
        // TV devices don't support PiP.
        if (isTelevisionDevice()) return
        if (width > 0 && height > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val rational = videoAspectRatioOrNull(width, height)
            if (rational != null) {
                pipAspectRatio = rational
                if (isInPictureInPictureMode) {
                    try {
                        setPictureInPictureParams(PictureInPictureParams.Builder().setAspectRatio(rational).build())
                    } catch (e: Exception) {
                        Log.w("PIP", "setPictureInPictureParams failed", e)
                    }
                }
            }
        }
    }

    fun enterPlayerPictureInPictureMode(): Boolean {
        // TV devices don't support PiP.
        if (isTelevisionDevice()) return false
        if (!supportsPictureInPicture() || isInPictureInPictureMode) {
            return false
        }
        
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val builder = PictureInPictureParams.Builder()
            pipAspectRatio?.let { builder.setAspectRatio(it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(true)
                builder.setSeamlessResizeEnabled(true)
            }
            val params = builder.build()
            try {
                setPictureInPictureParams(params)
                enterPictureInPictureMode(params)
            } catch (e: Exception) {
                Log.w("PIP", "enterPictureInPictureMode failed — device may not support PiP", e)
                false
            }
        } else {
            false
        }
    }

    private fun videoAspectRatioOrNull(width: Int, height: Int): Rational? {
        if (width <= 0 || height <= 0) return null
        val ratio = width.toFloat() / height.toFloat()
        val clamped = ratio.coerceIn(0.41f, 2.39f)
        val numerator = (clamped * 10_000).toInt()
        return Rational(numerator, 10_000)
    }

    private fun supportsPictureInPicture(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }
}
