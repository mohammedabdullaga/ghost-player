package com.eliteprime.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.size.Precision
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.config.IntroMediaCache
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.remote.proxy.NetworkManager
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.sync.CatalogSyncWorker
import com.eliteprime.app.data.sync.VodSyncWorker
import com.eliteprime.app.di.LegacyMediaAuth
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.domain.model.BrandIntroConfig
import com.eliteprime.app.util.DeviceRenderProfile
import com.eliteprime.app.util.RenderTier
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class MeemApp : Application(), SingletonImageLoader.Factory {
    // Keep only tiny SharedPreferences-backed repos eager so Application.onCreate() finishes in <15ms.
    @Inject lateinit var preferenceRepository: PreferenceRepository
    @Inject lateinit var cloudflareConfigRepository: CloudflareConfigRepository

    // Defer heavy Firebase (Crashlytics & Trending only), OkHttp, and native library singletons off the cold-start main thread.
    @Inject lateinit var networkManager: Lazy<NetworkManager>
    @Inject lateinit var configRepository: Lazy<ConfigRepository>
    @Inject @LegacyMediaAuth lateinit var legacyMediaAuth: Lazy<FirebaseAuth>
    @Inject lateinit var okHttpClient: Lazy<OkHttpClient>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val tier = DeviceRenderProfile.getTier()
        val isReduced = tier == RenderTier.REDUCED
        // RGB_565 cuts opaque JPEG poster RAM in half on REDUCED devices, safely allowing a
        // larger memory cache that prevents scroll thrashing and repeated disk decodes.
        val memPercent = if (isReduced) 0.14 else 0.22
        val diskBytes = if (isReduced) 64L * 1024 * 1024 else 128L * 1024 * 1024

        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(okHttpClient.get()))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, memPercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(diskBytes)
                    .build()
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .precision(Precision.INEXACT)
            .allowRgb565(isReduced)
            .crossfade(if (isReduced) 0 else 120)
            .build()
    }

    private fun prefetchIntroMediaIfNeeded(config: BrandConfig, allowVideoDownloadNow: Boolean = true) {
        val intro = config.intro
        if (!intro.isPlayable()) {
            appScope.launch { IntroMediaCache.clearAll(this@MeemApp) }
            return
        }
        val url = intro.resolvedMediaUrl() ?: return
        when (intro.resolvedMediaType()) {
            BrandIntroConfig.MEDIA_TYPE_IMAGE -> {
                runCatching {
                    val request = ImageRequest.Builder(this)
                        .data(url)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build()
                    SingletonImageLoader.get(this).enqueue(request)
                }
            }
            BrandIntroConfig.MEDIA_TYPE_VIDEO -> {
                if (allowVideoDownloadNow && IntroMediaCache.getCachedVideoFile(this, url) == null) {
                    appScope.launch {
                        IntroMediaCache.prefetchVideo(
                            context = this@MeemApp,
                            mediaUrl = url,
                            okHttpClient = okHttpClient.get()
                        )
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()

        // Fast, synchronous main-thread setup only (<10ms) so Android renders the first frame immediately.
        runCatching { DeviceRenderProfile.initialize(this) }
        preferenceRepository.applySavedLocale()

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                Log.d("MeemApp", "Activity Resumed: ${activity.localClassName}, refreshing Cloudflare config")
                cloudflareConfigRepository.triggerBackgroundRefresh(
                    forceRefresh = false,
                    ttlMs = CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
                ) { updated ->
                    prefetchIntroMediaIfNeeded(updated)
                    configRepository.get().syncBrandConfigUpdate(updated)
                }
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })

        // Split background warm-up into two priority tiers so the first ~1.2s of CPU & I/O belong
        // exclusively to the Opening Intro + ObjectBox + Dashboard composition (zero launch contention).
        appScope.launch {
            // Tier 1 (Immediate): Pre-warm Coil disk cache + pre-cache configured opening intro image
            // (video download is deferred to Tier 2 so it never competes with first-run streaming)
            runCatching {
                SingletonImageLoader.get(this@MeemApp).diskCache?.openSnapshot("__prewarm__")?.close()
                prefetchIntroMediaIfNeeded(
                    config = cloudflareConfigRepository.currentConfig(),
                    allowVideoDownloadNow = false
                )
            }

            // Refresh multi-brand Cloudflare config quietly (uses 60s foreground TTL if already cached)
            cloudflareConfigRepository.triggerBackgroundRefresh(
                forceRefresh = !cloudflareConfigRepository.isLoadedFromRemote.value,
                ttlMs = CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
            ) { updated ->
                prefetchIntroMediaIfNeeded(updated, allowVideoDownloadNow = false)
                runCatching { configRepository.get().syncBrandConfigUpdate(updated) }
            }

            // Tier 2 (Deferred 1.2s): Pre-cache intro video to disk + Firebase, native proxy lib & WorkManager
            delay(1_200L)
            prefetchIntroMediaIfNeeded(
                config = cloudflareConfigRepository.currentConfig(),
                allowVideoDownloadNow = true
            )

            // Initialize Firebase Crashlytics & Trending auth off the main thread
            try {
                FirebaseApp.initializeApp(this@MeemApp)
                val crashlytics = FirebaseCrashlytics.getInstance()
                crashlytics.setCrashlyticsCollectionEnabled(true)
                val isTv = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
                crashlytics.setCustomKey("is_tv", isTv)
                crashlytics.setCustomKey("render_tier", DeviceRenderProfile.getTier().name)
                Log.i("MeemApp", "Firebase Crashlytics initialized successfully")

                // Silent Anonymous Auth on legacy elitprime-a6b59 strictly for Trending reads/writes
                val legacyAuth = legacyMediaAuth.get()
                if (legacyAuth.currentUser == null) {
                    legacyAuth.signInAnonymously()
                        .addOnSuccessListener {
                            Log.i("MeemApp", "Trending Firebase Anonymous Auth signed in: ${it.user?.uid}")
                        }
                        .addOnFailureListener { e ->
                            Log.w("MeemApp", "Trending Firebase Anonymous Auth failed: ${e.message}")
                        }
                }
            } catch (e: Exception) {
                Log.e("MeemApp", "Firebase initialization failed: ${e.message}")
            }

            // Initialize network/proxy (including native lib load) off the main thread
            runCatching { networkManager.get().init() }

            runCatching { CatalogSyncWorker.schedulePeriodicSync(this@MeemApp) }
            runCatching { VodSyncWorker.scheduleSilentSync(this@MeemApp) }
        }
    }
}
