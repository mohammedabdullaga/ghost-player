package com.eliteprime.app.data.config

import android.util.Log
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.domain.model.AppUpdateConfig
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.domain.model.ConfigResponse
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.HostEntry
import com.eliteprime.app.domain.model.LiveStreamFormatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Unified app configuration facade backed exclusively by the Cloudflare Control Panel
 * ([CloudflareConfigRepository]). Legacy `api.dropremax.site`, Firebase Remote Config,
 * and Firestore `public_config` are no longer queried.
 */
@Singleton
class ConfigRepository @Inject constructor(
    private val controlPlaneRepository: ControlPlaneRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository,
    private val appUpdateManager: com.eliteprime.app.data.update.AppUpdateManager
) {
    private val TAG = "ConfigRepository"
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val isByeDpiAvailable: StateFlow<Boolean> = cloudflareConfigRepository.brandConfig
        .map { it.byedpiAvailable }
        .stateIn(
            scope = repoScope,
            started = SharingStarted.Eagerly,
            initialValue = cloudflareConfigRepository.currentConfig().byedpiAvailable
        )

    val defaultLiveStreamFormat: StateFlow<LiveStreamFormatMode> = cloudflareConfigRepository.brandConfig
        .map { it.resolvedLiveStreamFormat() }
        .stateIn(
            scope = repoScope,
            started = SharingStarted.Eagerly,
            initialValue = cloudflareConfigRepository.currentConfig().resolvedLiveStreamFormat()
        )

    private val _availableUpdate = MutableStateFlow<AppUpdateConfig?>(null)
    val availableUpdate: StateFlow<AppUpdateConfig?> = _availableUpdate.asStateFlow()

    companion object {
        const val IN_APP_UPDATES_ENABLED = false
        val HARDCODED_HOSTS = listOf(
            HostEntry(url = "http://newbh4k.store", priority = 1, status = "active")
        )
    }

    init {
        Log.d(TAG, "ConfigRepository initialized (Cloudflare-only)")
    }

    fun currentAppName(): String = cloudflareConfigRepository.currentAppName()

    fun currentBrandConfig(): BrandConfig = cloudflareConfigRepository.currentConfig()

    fun currentAppBrandId(): String = cloudflareConfigRepository.getAppBrandId()

    fun currentCatalogBrandId(): String = cloudflareConfigRepository.getActiveCatalogBrandId()

    fun getDefaultLiveStreamFormat(): LiveStreamFormatMode =
        cloudflareConfigRepository.currentConfig().resolvedLiveStreamFormat()

    fun refreshRemoteConfig(force: Boolean = false) {
        cloudflareConfigRepository.triggerBackgroundRefresh(
            forceRefresh = force,
            ttlMs = CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
        ) { updated ->
            syncBrandConfigUpdate(updated)
        }
    }

    suspend fun fetchConfig(forceRefresh: Boolean = false): ConfigResponse? = withContext(Dispatchers.IO) {
        val brand = cloudflareConfigRepository.refresh(
            forceRefresh = forceRefresh,
            ttlMs = if (forceRefresh) 0L else CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
        )
        syncBrandConfigUpdate(brand)
        brand.toConfigResponse()
    }

    suspend fun activateCatalogBrand(
        catalogBrandId: String?,
        forceRefresh: Boolean = true
    ): BrandConfig = withContext(Dispatchers.IO) {
        val merged = cloudflareConfigRepository.setActiveCatalogBrandId(
            catalogBrandId = catalogBrandId,
            forceRefresh = forceRefresh
        )
        syncBrandConfigUpdate(merged)
        merged
    }

    fun resetCatalogBrandToAppDefault() {
        cloudflareConfigRepository.resetCatalogBrandToAppDefault()
    }

    /**
     * Ordered login candidates: installed app's own IPTV hosts first, followed by hosts of
     * Cloudflare-linked partner brands (e.g. Arena hosts inside MeeM TV app).
     */
    data class LoginHostCandidate(
        val url: String,
        val brandId: String,
        val priority: Int
    )

    fun getLoginHosts(): List<LoginHostCandidate> {
        val appCfg = cloudflareConfigRepository.currentAppConfig()
        val appBrandId = appCfg.brandId.trim().lowercase().ifBlank { cloudflareConfigRepository.getAppBrandId() }
        val combined = mutableListOf<LoginHostCandidate>()

        fun addUnique(rawUrl: String?, ownerBrandId: String) {
            val normalized = rawUrl?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: return
            if (combined.none { it.url.trimEnd('/').equals(normalized, ignoreCase = true) }) {
                combined.add(
                    LoginHostCandidate(
                        url = normalized,
                        brandId = ownerBrandId,
                        priority = combined.size + 1
                    )
                )
            }
        }

        // 1) Own brand's hosts always tried first
        appCfg.resolvedHosts().forEach { addUnique(it, appBrandId) }

        // 2) Linked partner brands' hosts tried seamlessly on fallback
        appCfg.resolvedPartnerBrands().forEach { partner ->
            val partnerId = partner.brandId.trim().lowercase()
            if (partnerId.isNotBlank()) {
                partner.resolvedHosts().forEach { addUnique(it, partnerId) }
            }
        }

        if (combined.isEmpty()) {
            HARDCODED_HOSTS.forEach { addUnique(it.url, appBrandId) }
        }
        return combined
    }

    fun resolveCatalogBrandIdForHost(serverUrl: String): String {
        val normalizedTarget = serverUrl.trim().trimEnd('/').lowercase()
        val appCfg = cloudflareConfigRepository.currentAppConfig()
        val appBrandId = appCfg.brandId.trim().lowercase().ifBlank { cloudflareConfigRepository.getAppBrandId() }
        if (normalizedTarget.isBlank()) return appBrandId

        if (appCfg.resolvedHosts().any { it.trim().trimEnd('/').lowercase() == normalizedTarget }) {
            return appBrandId
        }
        for (partner in appCfg.resolvedPartnerBrands()) {
            if (partner.resolvedHosts().any { it.trim().trimEnd('/').lowercase() == normalizedTarget }) {
                return partner.brandId.trim().lowercase()
            }
        }
        return appBrandId
    }

    fun getActiveHosts(): List<HostEntry> {
        val cfCfg = cloudflareConfigRepository.currentConfig()
        val combined = mutableListOf<HostEntry>()

        fun addUnique(url: String?) {
            val normalized = url?.trim()?.trimEnd('/')?.takeIf { it.isNotBlank() } ?: return
            if (combined.none { it.url.trimEnd('/').equals(normalized, ignoreCase = true) }) {
                combined.add(HostEntry(url = normalized, priority = combined.size + 1, status = "active"))
            }
        }

        cfCfg.resolvedHosts().forEach { addUnique(it) }
        if (combined.isEmpty()) {
            HARDCODED_HOSTS.forEach { addUnique(it.url) }
        }
        return combined.ifEmpty { HARDCODED_HOSTS }
    }

    fun getProxyHosts(): List<String> {
        val cfCfg = cloudflareConfigRepository.currentConfig()
        val hosts = mutableListOf<String>()
        cfCfg.resolvedHosts().forEach { cfHost ->
            cfHost.removePrefix("http://").removePrefix("https://").substringBefore('/').substringBefore(':')
                .takeIf { it.isNotBlank() }?.let { hosts.add(it) }
        }
        hosts.addAll(cfCfg.resolvedProxyHosts())
        return hosts.distinct()
    }

    fun getControlPlaneProxyConfig(): Pair<Boolean, String> {
        val cfg = controlPlaneRepository.currentConfig()
        return cfg.proxyEnabled to (cfg.resolvedProxyLeaseEndpoint() ?: "")
    }

    /**
     * Returns the TMDB API key configured in the Cloudflare Control Panel for this brand,
     * or null when not configured / not yet loaded.
     */
    fun getTmdbApiKey(): String? {
        return cloudflareConfigRepository.currentConfig().resolvedTmdbApiKey()
    }

    /**
     * Returns the Cloudflare-provided TMDB API key immediately if available, or awaits
     * a Cloudflare config refresh once before returning. Never falls back to a hardcoded key.
     */
    suspend fun ensureTmdbApiKey(): String? {
        getTmdbApiKey()?.let { return it }
        val refreshed = cloudflareConfigRepository.refresh(
            forceRefresh = !cloudflareConfigRepository.hasRemoteConfig(),
            ttlMs = CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
        )
        return refreshed.resolvedTmdbApiKey()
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

    fun syncBrandConfigUpdate(
        brandConfig: BrandConfig = cloudflareConfigRepository.currentConfig(),
        ignoreSessionDismiss: Boolean = false
    ): AppUpdateConfig? {
        return syncControlPlaneUpdate(
            controlConfig = controlPlaneRepository.currentConfig(),
            brandConfig = brandConfig,
            ignoreSessionDismiss = ignoreSessionDismiss
        )
    }

    fun syncControlPlaneUpdate(
        controlConfig: ControlPlaneConfig = controlPlaneRepository.currentConfig(),
        ignoreSessionDismiss: Boolean = false,
        brandConfig: BrandConfig = cloudflareConfigRepository.currentConfig()
    ): AppUpdateConfig? {
        if (ignoreSessionDismiss) {
            appUpdateManager.clearIgnoredVersion()
        }
        val update = brandConfig.toAppUpdateConfigOrNull(BuildConfig.VERSION_CODE)
            ?: controlConfig.toAppUpdateConfigOrNull(BuildConfig.VERSION_CODE)
        if (update != null) {
            if (!ignoreSessionDismiss && appUpdateManager.isVersionIgnored(update.resolvedVersionCode)) {
                Log.i(TAG, "Suppressing ignored OTA update versionCode=${update.resolvedVersionCode} until a newer release or manual check")
                _availableUpdate.value = null
                return null
            }
            val isForced = update.force_update || BuildConfig.VERSION_CODE < update.min_supported_version_code
            Log.i(
                TAG,
                "Cloudflare update available: code=${update.resolvedVersionCode} vs current=${BuildConfig.VERSION_CODE}, forced=$isForced, ignoreDismiss=$ignoreSessionDismiss"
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

    fun checkForAppUpdate(config: ConfigResponse? = null): AppUpdateConfig? {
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

    private fun BrandConfig.toConfigResponse(): ConfigResponse {
        val entries = resolvedHosts().mapIndexed { idx, url ->
            HostEntry(url = url, priority = idx + 1, status = "active")
        }
        val proxies = resolvedProxyHosts()
        return ConfigResponse(
            hosts = entries,
            tmdb_api_key = resolvedTmdbApiKey().orEmpty(),
            proxy_host = proxies.firstOrNull(),
            proxy_hosts = proxies,
            update = toAppUpdateConfigOrNull(BuildConfig.VERSION_CODE)
        )
    }
}
