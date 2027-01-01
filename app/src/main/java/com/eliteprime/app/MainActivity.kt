package com.eliteprime.app

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.config.ControlPlaneRepository
import com.eliteprime.app.data.local.entity.XtreamAccount
import com.eliteprime.app.data.local.entity.XtreamAccount_
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.data.repository.UserCloudSyncRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.data.update.AppUpdateManager
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.UserProfile
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.MainShell
import com.eliteprime.app.ui.components.AppUpdateDialog
import com.eliteprime.app.ui.components.ControlPlaneAnnouncementBanner
import com.eliteprime.app.ui.components.ControlPlaneMaintenanceOverlay
import com.eliteprime.app.ui.components.LocalOpeningIntroActive
import com.eliteprime.app.ui.components.OpeningIntroOverlay
import com.eliteprime.app.ui.components.OpeningIntroSessionGuard
import com.eliteprime.app.ui.navigation.LastDestinationStore
import com.eliteprime.app.ui.screens.profiles.ProfileSelectionScreen
import com.eliteprime.app.ui.theme.LocalActiveProfile
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalControlPlaneConfig
import com.eliteprime.app.ui.theme.LocalOpenProfilePicker
import com.eliteprime.app.ui.theme.LocalProfilePickerActive
import com.eliteprime.app.ui.theme.MeemTheme
import com.eliteprime.app.ui.tv.TvMainShell
import com.eliteprime.app.util.DeviceRenderProfile
import com.eliteprime.app.util.LocalRenderTier
import com.eliteprime.app.util.isTelevisionDevice
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import io.objectbox.BoxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** Minimal core boot dependencies required to mount Login or Dashboard immediately. */
private data class MainBootState(
    val hasActiveAccount: Boolean,
    val playerEngine: PlayerEngine,
    val profileRepository: ProfileRepository
)

/** Secondary background services hydrated off the critical launch path after core boot. */
private data class MainAuxState(
    val configRepository: ConfigRepository,
    val controlPlaneRepository: ControlPlaneRepository,
    val appUpdateManager: AppUpdateManager
)

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    // Lightweight singletons kept eager so MainActivity.onCreate() draws Frame 1 immediately.
    @Inject lateinit var globalPlayerState: GlobalPlayerState
    @Inject lateinit var preferenceRepository: PreferenceRepository
    @Inject lateinit var cloudflareConfigRepository: CloudflareConfigRepository
    @Inject lateinit var lastDestinationStore: LastDestinationStore

    // Heavy ObjectBox, Firebase, Retrofit, and PlayerEngine singletons are resolved off the main
    // thread after Frame 1 renders so cold boot never stalls behind a multi-second black screen.
    @Inject lateinit var boxStoreLazy: Lazy<BoxStore>
    @Inject lateinit var playerEngineLazy: Lazy<PlayerEngine>
    @Inject lateinit var configRepositoryLazy: Lazy<ConfigRepository>
    @Inject lateinit var controlPlaneRepositoryLazy: Lazy<ControlPlaneRepository>
    @Inject lateinit var appUpdateManagerLazy: Lazy<AppUpdateManager>
    @Inject lateinit var xtreamRepositoryLazy: Lazy<XtreamRepository>
    @Inject lateinit var userCloudSyncRepositoryLazy: Lazy<UserCloudSyncRepository>
    @Inject lateinit var profileRepositoryLazy: Lazy<ProfileRepository>

    private val _pictureInPictureModeFlow = MutableStateFlow(false)
    val pictureInPictureModeFlow: StateFlow<Boolean> = _pictureInPictureModeFlow.asStateFlow()

    private var pipAspectRatio: Rational? = null
    private var pipEnabled: Boolean = false

    @Volatile
    private var coreBootReady: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Resolve initial orientation immediately using lightweight SharedPreferences (no DB hit on UI thread)
        val isTv = isTelevisionDevice()
        if (isTv) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            val savedOrientation = preferenceRepository.preferredOrientation.value
            requestedOrientation = if (savedOrientation == "LANDSCAPE") {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = "android.permission.POST_NOTIFICATIONS"
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(permission), 101)
            }
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        applyImmersiveMode()

        _pictureInPictureModeFlow.value = isInPictureInPictureMode

        setContent {
            val isTvDevice = isTelevisionDevice()
            val renderTier = DeviceRenderProfile.getTier()
            val brandConfig by cloudflareConfigRepository.brandConfig.collectAsState()
            val hasRemoteBrandConfig by cloudflareConfigRepository.isLoadedFromRemote.collectAsState()
            val userThemePreset by preferenceRepository.userThemePreset.collectAsState()
            val playerMode by globalPlayerState.mode.collectAsState()
            val scope = rememberCoroutineScope()

            var bootState by remember { mutableStateOf<MainBootState?>(null) }
            var auxState by remember { mutableStateOf<MainAuxState?>(null) }
            var dismissedBannerText by remember { mutableStateOf<String?>(null) }
            var isRetryingMaintenance by remember { mutableStateOf(false) }
            var showOpeningIntro by remember {
                mutableStateOf(!OpeningIntroSessionGuard.hasShownThisSession && brandConfig.intro.isPlayable())
            }
            var introColdBootWindowOpen by remember { mutableStateOf(!OpeningIntroSessionGuard.hasShownThisSession) }

            // Fast core bootstrap (ObjectBox account check + PlayerEngine only) off the main thread
            // so the Dashboard starts loading in parallel behind the Opening Intro without waiting
            // for Firebase, RemoteConfig, or UpdateManager.
            LaunchedEffect(Unit) {
                val resolved = withContext(Dispatchers.IO) {
                    val store = boxStoreLazy.get()
                    val accountBox = store.boxFor(XtreamAccount::class.java)
                    val hasAccount = runCatching {
                        accountBox.query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() } != null
                    }.getOrDefault(false)
                    val engine = playerEngineLazy.get()
                    val profileRepo = profileRepositoryLazy.get()
                    MainBootState(
                        hasActiveAccount = hasAccount,
                        playerEngine = engine,
                        profileRepository = profileRepo
                    )
                }
                coreBootReady = true
                bootState = resolved

                if (!isTvDevice && !resolved.hasActiveAccount) {
                    // Login page on mobile is always strictly portrait
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    preferenceRepository.setPreferredOrientation("PORTRAIT")
                }

                // Defer secondary Firebase/ControlPlane/OTA & cloud sync off the cold-start critical path
                launch(Dispatchers.IO) {
                    delay(1_200L)
                    val aux = MainAuxState(
                        configRepository = configRepositoryLazy.get(),
                        controlPlaneRepository = controlPlaneRepositoryLazy.get(),
                        appUpdateManager = appUpdateManagerLazy.get()
                    )
                    withContext(Dispatchers.Main) {
                        auxState = aux
                    }
                    runCatching { FirebaseCrashlytics.getInstance().log("MainActivity core bootstrap completed") }
                    if (resolved.hasActiveAccount) {
                        delay(400L)
                        runCatching {
                            userCloudSyncRepositoryLazy.get().triggerLaunchSync()
                        }.onFailure { e ->
                            runCatching { FirebaseCrashlytics.getInstance().recordException(e) }
                        }
                        runCatching {
                            xtreamRepositoryLazy.get().enforceLatestConfigHostAndSync()
                        }.onFailure { e ->
                            runCatching { FirebaseCrashlytics.getInstance().recordException(e) }
                        }
                    }
                }
            }

            // Gentle Cloudflare config foreground sync (respects 60s TTL — no 20s Firestore polling)
            LaunchedEffect(auxState) {
                val cfgRepo = auxState?.configRepository ?: return@LaunchedEffect
                this@MainActivity.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    val refreshed = cloudflareConfigRepository.refresh(
                        forceRefresh = false,
                        ttlMs = com.eliteprime.app.data.config.CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
                    )
                    cfgRepo.syncBrandConfigUpdate(refreshed)
                }
            }

            LaunchedEffect(Unit) {
                if (introColdBootWindowOpen) {
                    delay(1_500L)
                    introColdBootWindowOpen = false
                    if (!showOpeningIntro) {
                        OpeningIntroSessionGuard.hasShownThisSession = true
                    }
                }
            }

            LaunchedEffect(brandConfig.intro, introColdBootWindowOpen) {
                if (introColdBootWindowOpen &&
                    !OpeningIntroSessionGuard.hasShownThisSession &&
                    !showOpeningIntro &&
                    brandConfig.intro.isPlayable()
                ) {
                    showOpeningIntro = true
                }
            }

            val controlConfig by remember(auxState) {
                auxState?.controlPlaneRepository?.config ?: MutableStateFlow(ControlPlaneConfig.DEFAULT)
            }.collectAsState()
            val availableUpdate by remember(auxState) {
                auxState?.configRepository?.availableUpdate ?: MutableStateFlow(null)
            }.collectAsState()

            val effectiveMaintenanceMode = brandConfig.maintenance.enabled || controlConfig.maintenanceMode
            val effectiveControlConfig = remember(controlConfig, brandConfig) {
                val resolvedName = brandConfig.resolvedAppName()
                val resolvedLogo = brandConfig.resolvedInsideLogoUrl() ?: controlConfig.inAppLogoUrl
                val resolvedSupportMsg = brandConfig.resolvedSupportMessage(controlConfig.supportMessage)
                val sanitizedTheme = brandConfig.theme.sanitized()
                controlConfig.copy(
                    maintenanceMode = effectiveMaintenanceMode,
                    maintenanceMessage = if (brandConfig.maintenance.enabled) {
                        brandConfig.maintenance.message.ifBlank { controlConfig.maintenanceMessage }
                    } else {
                        controlConfig.maintenanceMessage
                    },
                    appDisplayName = resolvedName,
                    inAppLogoUrl = resolvedLogo,
                    supportMessage = resolvedSupportMsg,
                    primaryAccentHex = sanitizedTheme.primaryHex,
                    surfaceColorHex = sanitizedTheme.surfaceHex
                )
            }

            LaunchedEffect(auxState, controlConfig, brandConfig) {
                auxState?.configRepository?.syncControlPlaneUpdate(
                    controlConfig = controlConfig,
                    brandConfig = brandConfig
                )
            }

            // Reset local dismiss state if admin clears the top banner so republishing the same message shows again
            LaunchedEffect(controlConfig.announcementBanner) {
                if (controlConfig.announcementBanner.isBlank()) {
                    dismissedBannerText = null
                }
            }

            // Immediately halt active playback & detach TV SurfaceView whenever Maintenance Mode activates
            LaunchedEffect(effectiveMaintenanceMode, bootState) {
                if (effectiveMaintenanceMode) {
                    runCatching {
                        bootState?.playerEngine?.pause()
                        globalPlayerState.activeEngine.value?.pause()
                        globalPlayerState.hide()
                    }
                }
            }

            val isIntroVisible = !effectiveMaintenanceMode && showOpeningIntro && brandConfig.intro.isPlayable()
            val activeProfile by remember(bootState) {
                bootState?.profileRepository?.activeProfile ?: MutableStateFlow(UserProfile.defaultMain())
            }.collectAsState()
            val askProfileOnLaunch by remember(bootState) {
                bootState?.profileRepository?.askProfileOnLaunch ?: MutableStateFlow(false)
            }.collectAsState()
            val hasSelectedProfileThisSession by remember(bootState) {
                bootState?.profileRepository?.hasSelectedProfileThisSession ?: MutableStateFlow(true)
            }.collectAsState()
            var manualProfilePickerOpen by remember { mutableStateOf(false) }

            val isStartupProfileGateVisible = bootState != null &&
                bootState!!.hasActiveAccount &&
                !effectiveMaintenanceMode &&
                !isIntroVisible &&
                askProfileOnLaunch &&
                !hasSelectedProfileThisSession
            val isProfilePickerVisible = !effectiveMaintenanceMode &&
                !isIntroVisible &&
                (manualProfilePickerOpen || isStartupProfileGateVisible)

            CompositionLocalProvider(
                LocalRenderTier provides renderTier,
                LocalControlPlaneConfig provides effectiveControlConfig,
                LocalBrandConfig provides brandConfig,
                LocalOpeningIntroActive provides isIntroVisible,
                LocalActiveProfile provides activeProfile,
                LocalOpenProfilePicker provides { manualProfilePickerOpen = true },
                LocalProfilePickerActive provides isProfilePickerVisible
            ) {
                MeemTheme(
                    controlPlaneConfig = effectiveControlConfig,
                    brandConfig = brandConfig,
                    userThemePreset = userThemePreset,
                    useBrandThemeColors = hasRemoteBrandConfig
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val readyBoot = bootState
                        val readyAux = auxState

                        // Layer 0: Clean loading spinner while core boot finishes (~100ms), then pre-mount
                        // the Dashboard IMMEDIATELY underneath the Opening Intro so shelves load in parallel.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .focusProperties {
                                    if (isIntroVisible || effectiveMaintenanceMode || isProfilePickerVisible) {
                                        onEnter = { cancelFocusChange() }
                                    }
                                }
                                .focusGroup()
                        ) {
                            if (readyBoot == null) {
                                LaunchLoadingScreen()
                            } else {
                                val startDest = if (readyBoot.hasActiveAccount) "home" else "login"
                                Column(modifier = Modifier.fillMaxSize()) {
                                    if (controlConfig.announcementBanner.isNotBlank() &&
                                        dismissedBannerText != controlConfig.announcementBanner &&
                                        playerMode != PlayerViewMode.FULLSCREEN
                                    ) {
                                        ControlPlaneAnnouncementBanner(
                                            message = controlConfig.announcementBanner,
                                            accentColor = LocalBrandPalette.current.primary,
                                            surfaceColor = LocalBrandPalette.current.surface,
                                            isTv = isTvDevice,
                                            onDismiss = { dismissedBannerText = controlConfig.announcementBanner }
                                        )
                                    }

                                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                        if (isTvDevice) {
                                            TvMainShell(
                                                playerEngine = readyBoot.playerEngine,
                                                globalPlayerState = globalPlayerState,
                                                lastDestinationStore = lastDestinationStore,
                                                startDestination = startDest,
                                                skipLastDestinationRestore = askProfileOnLaunch
                                            )
                                        } else {
                                            MainShell(
                                                playerEngine = readyBoot.playerEngine,
                                                globalPlayerState = globalPlayerState,
                                                preferenceRepository = preferenceRepository,
                                                lastDestinationStore = lastDestinationStore,
                                                startDestination = startDest,
                                                skipLastDestinationRestore = askProfileOnLaunch
                                            )
                                        }
                                    }
                                }

                                val updateToShow = availableUpdate
                                if (updateToShow != null && readyAux != null && !isIntroVisible) {
                                    AppUpdateDialog(
                                        updateConfig = updateToShow,
                                        appUpdateManager = readyAux.appUpdateManager,
                                        onDismissRequest = { readyAux.configRepository.dismissUpdateForSession() },
                                        onIgnoreVersion = { versionCode -> readyAux.configRepository.ignoreUpdateVersion(versionCode) }
                                    )
                                }
                            }
                        }

                        // Layer 1b: Netflix-style "Who's Watching?" Profile Picker & Kids Mode Gate
                        if (isProfilePickerVisible && readyBoot != null) {
                            ProfileSelectionScreen(
                                onProfileSelected = {
                                    readyBoot.profileRepository.markProfileSelectedForSession()
                                    manualProfilePickerOpen = false
                                },
                                onDismiss = if (manualProfilePickerOpen && !isStartupProfileGateVisible) {
                                    { manualProfilePickerOpen = false }
                                } else {
                                    null
                                }
                            )
                        }

                        // Layer 1: Single Opening Intro (<=5s, skippable) covering pre-loading Dashboard
                        if (isIntroVisible) {
                            OpeningIntroOverlay(
                                intro = brandConfig.intro,
                                isTv = isTvDevice,
                                onFinished = {
                                    OpeningIntroSessionGuard.hasShownThisSession = true
                                    introColdBootWindowOpen = false
                                    showOpeningIntro = false
                                }
                            )
                        }

                        // Layer 2: Maintenance overlay takes precedence when active
                        if (effectiveMaintenanceMode) {
                            ControlPlaneMaintenanceOverlay(
                                config = effectiveControlConfig,
                                isRetrying = isRetryingMaintenance,
                                isTv = isTvDevice,
                                onRetry = {
                                    if (!isRetryingMaintenance) {
                                        isRetryingMaintenance = true
                                        scope.launch {
                                            try {
                                                val refreshedBrand = cloudflareConfigRepository.refresh(forceRefresh = true)
                                                val refreshedControl = controlPlaneRepositoryLazy.get().refresh(force = true)
                                                configRepositoryLazy.get().syncControlPlaneUpdate(
                                                    controlConfig = refreshedControl,
                                                    brandConfig = refreshedBrand
                                                )
                                            } finally {
                                                isRetryingMaintenance = false
                                            }
                                        }
                                    }
                                }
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
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onPause() {
        super.onPause()
        lastDestinationStore.cancelPendingBackCommit()
        val ts = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        Log.i("MainActivity", "[$ts] [Lifecycle] MainActivity onPause() - App backgrounded")
        if (!isInPictureInPictureMode && coreBootReady) {
            try {
                playerEngineLazy.get().pause()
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
        if (coreBootReady) {
            // Resume pending OTA APK installation immediately if user just granted Install Unknown Apps permission
            appUpdateManagerLazy.get().recheckPermissionOnResume()
        }
        // Ensure keyboard is hidden on resume
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
    }

    override fun onStop() {
        super.onStop()
        lastDestinationStore.cancelPendingBackCommit()
        if (coreBootReady) {
            userCloudSyncRepositoryLazy.get().flushPendingChangesToCloud()
        }
        if (!isInPictureInPictureMode && coreBootReady) {
            try {
                playerEngineLazy.get().pause()
                globalPlayerState.activeEngine.value?.pause()
            } catch (e: Exception) {
                Log.e("MainActivity", "Error pausing player on stop", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        lastDestinationStore.resetSessionTracking()
        if (coreBootReady) {
            try {
                val engine = playerEngineLazy.get()
                engine.stop()
                engine.clearRenderBinding()
                globalPlayerState.hide()
            } catch (e: Exception) {
                Log.e("MainActivity", "Error stopping player on destroy", e)
                runCatching { FirebaseCrashlytics.getInstance().recordException(e) }
            }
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
        // TV devices do not support PiP.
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

/**
 * Lightweight, logo-free loading backdrop shown only if core ObjectBox/PlayerEngine bootstrap
 * is still finishing after the intro (or when no intro is configured).
 */
@Composable
private fun LaunchLoadingScreen() {
    val palette = LocalBrandPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = palette.primary,
            strokeWidth = 3.dp,
            modifier = Modifier.size(36.dp)
        )
    }
}
