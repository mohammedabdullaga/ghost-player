package com.eliteprime.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.config.ControlPlaneRepository
import com.eliteprime.app.data.remote.proxy.NetworkManager
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.sync.CatalogSyncWorker
import com.eliteprime.app.data.sync.VodSyncWorker
import com.eliteprime.app.di.LegacyMediaAuth
import com.eliteprime.app.util.DeviceRenderProfile
import com.eliteprime.app.util.RenderTier
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class MeemApp : Application(), SingletonImageLoader.Factory {
    @Inject lateinit var preferenceRepository: PreferenceRepository
    @Inject lateinit var networkManager: NetworkManager
    @Inject lateinit var configRepository: ConfigRepository
    @Inject lateinit var controlPlaneRepository: ControlPlaneRepository
    @Inject @LegacyMediaAuth lateinit var legacyMediaAuth: FirebaseAuth
    @Inject lateinit var okHttpClient: OkHttpClient

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val tier = DeviceRenderProfile.getTier()
        val memPercent = if (tier == RenderTier.REDUCED) 0.06 else 0.12

        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(okHttpClient))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, memPercent)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(32 * 1024 * 1024L) // 32MB limit as requested
                    .build()
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(tier != RenderTier.REDUCED)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        
        // Initialize Firebase explicitly
        try {
            FirebaseApp.initializeApp(this)
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCrashlyticsCollectionEnabled(true)
            val isTv = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
            crashlytics.setCustomKey("is_tv", isTv)
            Log.i("MeemApp", "Firebase initialized successfully")

            // Silent Anonymous Auth on legacy elitprime-a6b59 for Trending & Sports Radar write rules
            if (legacyMediaAuth.currentUser == null) {
                legacyMediaAuth.signInAnonymously()
                    .addOnSuccessListener {
                        Log.i("MeemApp", "Legacy media Firebase Anonymous Auth signed in (elitprime-a6b59): ${it.user?.uid}")
                    }
                    .addOnFailureListener { e ->
                        Log.w("MeemApp", "Legacy media Firebase Anonymous Auth failed: ${e.message}")
                    }
            }

            // Optional Anonymous Auth on primary meem-tv-control project (soft no-op if disabled)
            val primaryAuth = FirebaseAuth.getInstance()
            if (primaryAuth.currentUser == null) {
                primaryAuth.signInAnonymously()
                    .addOnSuccessListener {
                        Log.i("MeemApp", "Primary Firebase Anonymous Auth signed in (meem-tv-control): ${it.user?.uid}")
                    }
                    .addOnFailureListener { e ->
                        Log.d("MeemApp", "Primary Firebase Anonymous Auth not enabled yet: ${e.message}")
                    }
            }
        } catch (e: Exception) {
            Log.e("MeemApp", "Firebase initialization failed: ${e.message}")
        }

        try {
            DeviceRenderProfile.initialize(this)
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCustomKey("render_tier", DeviceRenderProfile.getTier().name)
        } catch (e: Exception) {
            Log.e("MeemApp", "DeviceRenderProfile initialization failed", e)
            FirebaseCrashlytics.getInstance().recordException(e)
        }
        preferenceRepository.applySavedLocale()

        Log.i("MeemApp", "Initializing Network and Config...")
        // Explicitly trigger remote config & MeeM control-plane refresh on app start
        configRepository.refreshRemoteConfig()
        controlPlaneRepository.triggerBackgroundRefresh { updated ->
            configRepository.syncControlPlaneUpdate(updated)
        }
        
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                Log.d("MeemApp", "Activity Resumed: ${activity.localClassName}, refreshing remote config")
                configRepository.refreshRemoteConfig()
                controlPlaneRepository.triggerBackgroundRefresh { updated ->
                    configRepository.syncControlPlaneUpdate(updated)
                }
            }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })

        // Initialize network/proxy immediately so it can react to local state
        networkManager.init()

        // Fetch config, pre-warm Coil DiskLruCache off main thread, and schedule background syncs
        appScope.launch {
            runCatching {
                // Pre-open Coil DiskLruCache journal in background to avoid 1.8s lock contention on first draw
                SingletonImageLoader.get(this@MeemApp).diskCache?.openSnapshot("__prewarm__")?.close()
            }
            configRepository.fetchConfig()
            CatalogSyncWorker.schedulePeriodicSync(this@MeemApp)
            VodSyncWorker.scheduleSilentSync(this@MeemApp)
        }
    }
}
