package com.eliteprime.app.data.config

import android.content.Context
import android.util.Log
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.domain.model.AppUpdateConfig
import com.eliteprime.app.domain.model.ConfigResponse
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.HostEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import com.google.firebase.crashlytics.FirebaseCrashlytics
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Singleton
class ConfigRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val controlPlaneRepository: ControlPlaneRepository,
    private val appUpdateManager: com.eliteprime.app.data.update.AppUpdateManager
) {
    private val TAG = "ConfigRepository"
    @Volatile
    private var cachedConfig: ConfigResponse? = null
    @Volatile
    private var lastConfigFetchMs: Long = 0L
    @Volatile
    private var lastRemoteConfigFetchMs: Long = 0L
    private val CONFIG_ENDPOINT = "https://api.dropremax.site/api/config"
    private val CONFIG_CACHE_TTL_MS = 60_000L

    private val remoteConfig: FirebaseRemoteConfig = FirebaseRemoteConfig.getInstance()
    private val _isByeDpiAvailable = MutableStateFlow(true)
    val isByeDpiAvailable = _isByeDpiAvailable.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AppUpdateConfig?>(null)
    val availableUpdate: StateFlow<AppUpdateConfig?> = _availableUpdate.asStateFlow()

    companion object {
        const val IN_APP_UPDATES_ENABLED = false
        val HARDCODED_HOSTS = listOf(
            HostEntry(url = "http://newbh4k.store", priority = 1, status = "active")
        )
    }

    init {
        Log.d(TAG, "ConfigRepository initialized (session-only)")
        setupRemoteConfig()
    }

    private fun setupRemoteConfig() {
        val configSettings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(if (BuildConfig.DEBUG) 60 else 3600)
            .build()
        remoteConfig.setConfigSettingsAsync(configSettings)
        remoteConfig.setDefaultsAsync(mapOf("byedpi_available" to true))
        
        // Immediately activate last known values from disk
        remoteConfig.activate().addOnCompleteListener { 
            val available = remoteConfig.getBoolean("byedpi_available")
            Log.i(TAG, "Remote Config activated (cached values). byedpi_available=$available")
            _isByeDpiAvailable.value = available
        }

        Log.d(TAG, "Firebase Remote Config initialized with default byedpi_available=true")
        refreshRemoteConfig()
    }

    fun refreshRemoteConfig(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastRemoteConfigFetchMs) < CONFIG_CACHE_TTL_MS) {
            return
        }
        lastRemoteConfigFetchMs = now
        Log.d(TAG, "refreshRemoteConfig() called")
        remoteConfig.fetchAndActivate()
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val updated = task.result
                    val available = remoteConfig.getBoolean("byedpi_available")
                    Log.i(TAG, "Remote config fetch success. Updated: $updated, byedpi_available: $available")
                    _isByeDpiAvailable.value = available
                } else {
                    val exception = task.exception
                    Log.e(TAG, "Remote config fetch failed: ${exception?.message}", exception)
                }
            }
    }

    suspend fun fetchConfig(forceRefresh: Boolean = false): ConfigResponse? = withContext(Dispatchers.IO) {
        val existing = cachedConfig
        val now = System.currentTimeMillis()
        if (!forceRefresh && existing != null && (now - lastConfigFetchMs) < CONFIG_CACHE_TTL_MS) {
            return@withContext existing
        }

        Log.d(TAG, "fetchConfig() - Current remote byedpi_available state: ${remoteConfig.getBoolean("byedpi_available")}")
        var attempts = 0
        val maxAttempts = 3
        
        while (attempts < maxAttempts) {
            Log.i(TAG, "Fetching remote config (Attempt ${attempts + 1}/$maxAttempts)")
            val request = Request.Builder()
                .url(CONFIG_ENDPOINT)
                .get()
                .header("Accept", "application/json")
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    val code = response.code
                    val body = response.body?.string().orEmpty()

                    if (response.isSuccessful) {
                        val config = json.decodeFromString<ConfigResponse>(body)
                        cachedConfig = config
                        lastConfigFetchMs = System.currentTimeMillis()
                        if (IN_APP_UPDATES_ENABLED) {
                            checkForAppUpdate(config)
                        } else {
                            _availableUpdate.value = null
                        }
                        Log.i(TAG, "Config successfully fetched and parsed")
                        return@withContext config
                    } else {
                        Log.e(TAG, "Failed to fetch config. Code: $code, Body: $body")
                        FirebaseCrashlytics.getInstance().log("Config fetch failed: HTTP $code")
                        FirebaseCrashlytics.getInstance().setCustomKey("config_error_code", code)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching config: ${e.message}", e)
                if (attempts == maxAttempts - 1) {
                    FirebaseCrashlytics.getInstance().recordException(e)
                }
            }
            attempts++
            if (attempts < maxAttempts) delay(1000)
        }
        cachedConfig
    }

    fun getActiveHosts(): List<HostEntry> {
        val controlCfg = controlPlaneRepository.currentConfig()
        val combined = mutableListOf<HostEntry>()

        fun addUnique(url: String?) {
            val normalized = url?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: return
            if (combined.none { it.url.trimEnd('/').equals(normalized, ignoreCase = true) }) {
                combined.add(HostEntry(url = normalized, priority = combined.size + 1, status = "active"))
            }
        }

        addUnique(controlCfg.resolvedStreamBaseUrl())
        controlCfg.resolvedBackupBaseUrls().forEach { addUnique(it) }
        HARDCODED_HOSTS.forEach { addUnique(it.url) }

        return combined.ifEmpty { HARDCODED_HOSTS }
    }

    fun getProxyHosts(): List<String> {
        val hosts = mutableListOf<String>()
        val controlCfg = controlPlaneRepository.currentConfig()
        controlCfg.resolvedHostName()?.let { hosts.add(it) }
        controlCfg.resolvedBackupBaseUrls().forEach { backup ->
            backup.removePrefix("http://").removePrefix("https://").substringBefore('/').substringBefore(':')
                .takeIf { it.isNotBlank() }?.let { hosts.add(it) }
        }
        hosts.add("newbh4k.store")
        val config = cachedConfig
        if (config != null) {
            config.proxy_host?.takeIf { it.isNotBlank() }?.let { hosts.add(it) }
            hosts.addAll(config.proxy_hosts.filter { it.isNotBlank() })
        }
        return hosts.distinct()
    }

    fun getControlPlaneProxyConfig(): Pair<Boolean, String> {
        val cfg = controlPlaneRepository.currentConfig()
        return cfg.proxyEnabled to (cfg.resolvedProxyLeaseEndpoint() ?: "")
    }

    fun getTmdbApiKey(): String? {
        return cachedConfig?.tmdb_api_key?.takeIf { it.isNotBlank() }
    }

    private var isDismissedForSession = false

    fun dismissUpdateForSession() {
        Log.i(TAG, "Update dismissed for current session")
        isDismissedForSession = true
        _availableUpdate.value = null
    }

    fun ignoreUpdateVersion(versionCode: Int) {
        Log.w(TAG, "Ignoring OTA update versionCode=$versionCode after failures")
        appUpdateManager.ignoreVersion(versionCode)
        isDismissedForSession = true
        _availableUpdate.value = null
    }

    fun syncControlPlaneUpdate(
        controlConfig: ControlPlaneConfig = controlPlaneRepository.currentConfig(),
        ignoreSessionDismiss: Boolean = false
    ): AppUpdateConfig? {
        if (ignoreSessionDismiss) {
            appUpdateManager.clearIgnoredVersion()
        }
        val update = controlConfig.toAppUpdateConfigOrNull(BuildConfig.VERSION_CODE)
        if (update != null) {
            if (!ignoreSessionDismiss && appUpdateManager.isVersionIgnored(update.resolvedVersionCode)) {
                Log.i(TAG, "Suppressing ignored OTA update versionCode=${update.resolvedVersionCode} until a newer release or manual check")
                _availableUpdate.value = null
                return null
            }
            val isForced = update.force_update || BuildConfig.VERSION_CODE < update.min_supported_version_code
            Log.i(
                TAG,
                "Control-plane update available: code=${update.resolvedVersionCode} vs current=${BuildConfig.VERSION_CODE}, forced=$isForced, ignoreDismiss=$ignoreSessionDismiss"
            )
            if (ignoreSessionDismiss) {
                isDismissedForSession = false
            }
            if (!isDismissedForSession || isForced) {
                _availableUpdate.value = update
            }
            return update
        }
        if (!IN_APP_UPDATES_ENABLED) {
            _availableUpdate.value = null
        }
        return null
    }

    fun checkForAppUpdate(config: ConfigResponse? = cachedConfig): AppUpdateConfig? {
        syncControlPlaneUpdate()?.let { return it }
        if (!IN_APP_UPDATES_ENABLED) {
            Log.d(TAG, "In-app updates are disabled for this build.")
            _availableUpdate.value = null
            return null
        }

        val update = config?.update ?: return null
        val currentVersionCode = BuildConfig.VERSION_CODE
        val isForced = update.force_update || currentVersionCode < update.min_supported_version_code

        return if (update.resolvedVersionCode > currentVersionCode && update.resolvedApkUrl.isNotBlank()) {
            Log.i(TAG, "New app update available: v${update.resolvedVersionName} (code ${update.resolvedVersionCode}) vs current code $currentVersionCode, isForced=$isForced")
            if (!isDismissedForSession || isForced) {
                _availableUpdate.value = update
            }
            update
        } else {
            Log.d(TAG, "No update available. Current version code $currentVersionCode is up to date (server code ${update.resolvedVersionCode}).")
            _availableUpdate.value = null
            null
        }
    }
}
