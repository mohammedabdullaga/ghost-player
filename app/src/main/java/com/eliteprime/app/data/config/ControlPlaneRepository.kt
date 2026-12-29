package com.eliteprime.app.data.config

import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.ProxyConfig
import com.eliteprime.app.domain.model.ProxyTestResult
import com.eliteprime.app.domain.model.Socks5ProxyConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Compatibility projection of [CloudflareConfigRepository] into [ControlPlaneConfig].
 *
 * Legacy Firestore `meem_control/public_config` and `meem_control/proxy_config` network polling
 * have been removed so all app configuration comes strictly from the Cloudflare Control Panel.
 */
@Singleton
class ControlPlaneRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val cloudflareConfigRepository: CloudflareConfigRepository,
    private val json: Json
) {
    companion object {
        private const val IP_CHECK_URL = "https://api.ipify.org?format=json"
        private const val FETCH_TIMEOUT_SECONDS = 8L

        internal fun parseFromFirestoreRestJson(rawJson: String, jsonParser: Json = Json): ControlPlaneConfig? {
            val flatMap = extractFirestoreFieldsMap(rawJson, jsonParser) ?: return null
            return parseFromMap(flatMap)
        }

        internal fun parseProxyFromFirestoreRestJson(rawJson: String, jsonParser: Json = Json): Socks5ProxyConfig? {
            val flatMap = extractFirestoreFieldsMap(rawJson, jsonParser) ?: return null
            return parseProxyFromMap(flatMap)
        }

        private fun extractFirestoreFieldsMap(rawJson: String, jsonParser: Json): Map<String, Any?>? {
            if (rawJson.isBlank()) return null
            val root = runCatching { jsonParser.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
            val fieldsObj = root["fields"] as? JsonObject ?: return null

            val flatMap = LinkedHashMap<String, Any?>(fieldsObj.size)
            for ((key, valueEl) in fieldsObj) {
                val valueObj = valueEl as? JsonObject ?: continue
                flatMap[key] = extractFirestoreRestValue(valueObj)
            }
            return flatMap
        }

        private fun extractFirestoreRestValue(valueObj: JsonObject): Any? {
            (valueObj["stringValue"] as? JsonPrimitive)?.let { return it.content }
            (valueObj["booleanValue"] as? JsonPrimitive)?.booleanOrNull?.let { return it }
            (valueObj["integerValue"] as? JsonPrimitive)?.let { prim ->
                prim.longOrNull?.let { return it }
                prim.content.toLongOrNull()?.let { return it }
            }
            (valueObj["doubleValue"] as? JsonPrimitive)?.let { prim ->
                prim.doubleOrNull?.let { return it }
                prim.content.toDoubleOrNull()?.let { return it }
            }
            return null
        }

        internal fun parseProxyFromMap(data: Map<String, Any?>?): Socks5ProxyConfig {
            if (data.isNullOrEmpty()) return Socks5ProxyConfig.EMPTY
            fun str(key: String, fallback: String = ""): String =
                (data[key] as? String) ?: fallback

            fun intVal(key: String, fallback: Int): Int = when (val raw = data[key]) {
                is Number -> raw.toInt()
                is String -> raw.trim().toIntOrNull() ?: fallback
                else -> fallback
            }

            fun boolVal(key: String, fallback: Boolean): Boolean =
                (data[key] as? Boolean) ?: fallback

            val rawHost = str("host").trim()
            val safeHost = if (rawHost.contains('@') || rawHost.any { it.isWhitespace() }) "" else rawHost
            return Socks5ProxyConfig(
                enabled = boolVal("enabled", false),
                protocol = str("protocol", "SOCKS5").ifBlank { "SOCKS5" },
                host = safeHost,
                port = intVal("port", 1080).coerceIn(0, 65535),
                username = str("username").trim(),
                password = str("password")
            )
        }

        internal fun parseFromMap(data: Map<String, Any?>?): ControlPlaneConfig {
            if (data.isNullOrEmpty()) return ControlPlaneConfig.DEFAULT
            val default = ControlPlaneConfig.DEFAULT

            fun str(key: String, fallback: String): String =
                (data[key] as? String)?.trim() ?: fallback

            fun intVal(key: String, fallback: Int): Int = when (val raw = data[key]) {
                is Number -> raw.toInt()
                is String -> raw.trim().toIntOrNull() ?: fallback
                else -> fallback
            }

            fun boolVal(key: String, fallback: Boolean): Boolean =
                (data[key] as? Boolean) ?: fallback

            val accentRaw = str("primaryAccentHex", default.primaryAccentHex)
            val surfaceRaw = str("surfaceColorHex", default.surfaceColorHex)
            val proxyModeRaw = str("proxyMode", default.proxyMode).lowercase()
            val safeProxyMode = when (proxyModeRaw) {
                ControlPlaneConfig.PROXY_MODE_OFF -> ControlPlaneConfig.PROXY_MODE_OFF
                ControlPlaneConfig.PROXY_MODE_FORCE -> ControlPlaneConfig.PROXY_MODE_FORCE
                else -> ControlPlaneConfig.PROXY_MODE_OPTIONAL
            }
            val playerEngineRaw = str("defaultPlayerEngine", default.defaultPlayerEngine).uppercase()
            val safePlayerEngine = if (playerEngineRaw == "VLC") "VLC" else "EXO"
            val decoderRaw = str("defaultDecoderMode", default.defaultDecoderMode).uppercase()
            val safeDecoder = if (decoderRaw in setOf("AUTO", "HW", "SW")) decoderRaw else "AUTO"
            val bufferRaw = str("liveBufferPreset", default.liveBufferPreset).uppercase()
            val safeBuffer = if (bufferRaw in setOf("AUTO", "LOW", "BALANCED", "HIGH")) bufferRaw else "AUTO"

            return ControlPlaneConfig(
                xtreamHost = str("xtreamHost", default.xtreamHost),
                xtreamPort = intVal("xtreamPort", default.xtreamPort).coerceIn(0, 65535),
                streamBaseUrl = str("streamBaseUrl", default.streamBaseUrl),
                backupHosts = str("backupHosts", default.backupHosts),
                appDisplayName = str("appDisplayName", default.appDisplayName).ifBlank { default.appDisplayName },
                inAppLogoUrl = str("inAppLogoUrl", ""),
                splashLogoUrl = str("splashLogoUrl", ""),
                loginBannerUrl = str("loginBannerUrl", ""),
                primaryAccentHex = if (ControlPlaneConfig.parseHexColorArgbOrNull(accentRaw) != null) accentRaw else default.primaryAccentHex,
                surfaceColorHex = if (ControlPlaneConfig.parseHexColorArgbOrNull(surfaceRaw) != null) surfaceRaw else default.surfaceColorHex,
                maintenanceMode = boolVal("maintenanceMode", false),
                maintenanceMessage = str("maintenanceMessage", ""),
                announcementBanner = str("announcementBanner", ""),
                minSupportedVersionCode = intVal("minSupportedVersionCode", 1).coerceAtLeast(1),
                latestVersionCode = intVal("latestVersionCode", 1).coerceAtLeast(1),
                forceUpdate = boolVal("forceUpdate", false),
                releaseNotes = str("releaseNotes", ""),
                apkDownloadUrl = str("apkDownloadUrl", ""),
                proxyEnabled = boolVal("proxyEnabled", false),
                proxyMode = safeProxyMode,
                proxyBypassDomains = str("proxyBypassDomains", default.proxyBypassDomains),
                proxyLeaseEndpoint = str("proxyLeaseEndpoint", ""),
                trendingEnabled = boolVal("trendingEnabled", true),
                sportsRadarEnabled = boolVal("sportsRadarEnabled", true),
                downloadsEnabled = boolVal("downloadsEnabled", true),
                qrPairingEnabled = boolVal("qrPairingEnabled", true),
                commentaryStudioEnabled = boolVal("commentaryStudioEnabled", true),
                vpnGuardEnabled = boolVal("vpnGuardEnabled", true),
                cloudUserSyncEnabled = boolVal("cloudUserSyncEnabled", true),
                defaultUserAgent = str("defaultUserAgent", default.defaultUserAgent).ifBlank { default.defaultUserAgent },
                defaultPlayerEngine = safePlayerEngine,
                defaultDecoderMode = safeDecoder,
                liveBufferPreset = safeBuffer,
                connectTimeoutSec = intVal("connectTimeoutSec", 60).coerceIn(5, 120),
                readTimeoutSec = intVal("readTimeoutSec", 600).coerceIn(15, 600),
                controlConfigTtlMinutes = intVal("controlConfigTtlMinutes", 15).coerceIn(1, 1440),
                supportWhatsappNumber = str("supportWhatsappNumber", default.supportWhatsappNumber),
                supportTelegramUrl = str("supportTelegramUrl", ""),
                supportWebsiteUrl = str("supportWebsiteUrl", ""),
                supportMessage = str("supportMessage", default.supportMessage)
            )
        }
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val directControlHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    val config: StateFlow<ControlPlaneConfig> = cloudflareConfigRepository.brandConfig
        .map { it.toControlPlaneConfig() }
        .stateIn(
            scope = repoScope,
            started = SharingStarted.Eagerly,
            initialValue = cloudflareConfigRepository.currentConfig().toControlPlaneConfig()
        )

    private val _proxyConfig = MutableStateFlow(Socks5ProxyConfig.EMPTY)
    val proxyConfig: StateFlow<Socks5ProxyConfig> = _proxyConfig.asStateFlow()

    private val _proxyAuthWarning = MutableStateFlow<String?>(null)
    val proxyAuthWarning: StateFlow<String?> = _proxyAuthWarning.asStateFlow()

    fun currentConfig(): ControlPlaneConfig = config.value
    fun currentProxyConfig(): Socks5ProxyConfig = _proxyConfig.value

    fun triggerBackgroundRefresh(
        force: Boolean = false,
        minIntervalMs: Long? = null,
        onUpdated: ((ControlPlaneConfig) -> Unit)? = null
    ) {
        repoScope.launch {
            val updated = refresh(force = force, minIntervalMs = minIntervalMs)
            onUpdated?.invoke(updated)
        }
    }

    suspend fun refresh(
        force: Boolean = false,
        minIntervalMs: Long? = null
    ): ControlPlaneConfig = withContext(Dispatchers.IO) {
        val ttlMs = minIntervalMs ?: CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
        val refreshedBrand = cloudflareConfigRepository.refresh(
            forceRefresh = force,
            ttlMs = if (force) 0L else ttlMs
        )
        refreshedBrand.toControlPlaneConfig()
    }

    suspend fun runProxyConnectionTest(): ProxyTestResult = withContext(Dispatchers.IO) {
        val publicCfg = refresh(force = true)
        val socksCfg = _proxyConfig.value

        if (!socksCfg.isConfigured()) {
            return@withContext ProxyTestResult(
                success = false,
                proxyEndpoint = "Not configured",
                hasAuthCredentials = false,
                statusMessage = "SOCKS5 proxy is disabled. App configuration is managed by the Cloudflare Control Panel."
            )
        }

        ProxyConfig.host = socksCfg.host
        ProxyConfig.port = socksCfg.port
        ProxyConfig.username = socksCfg.username
        ProxyConfig.password = socksCfg.password
        ProxyConfig.installSocks5Authenticator()

        val directIp = fetchExternalIp(directControlHttpClient).getOrNull()
        val socksProxy = try {
            Proxy(Proxy.Type.SOCKS, InetSocketAddress(socksCfg.host, socksCfg.port))
        } catch (e: Exception) {
            return@withContext ProxyTestResult(
                success = false,
                proxyEndpoint = socksCfg.maskedEndpoint(),
                hasAuthCredentials = socksCfg.username.isNotBlank(),
                directIp = directIp,
                statusMessage = "Cannot resolve SOCKS5 host '${socksCfg.host}': ${e.message}"
            )
        }

        val testProxyClient = okHttpClient.newBuilder()
            .proxySelector(java.net.ProxySelector.getDefault())
            .proxy(socksProxy)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()

        val startMs = System.currentTimeMillis()
        val proxiedResult = fetchExternalIp(testProxyClient)
        val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

        if (proxiedResult.isFailure) {
            val err = proxiedResult.exceptionOrNull()?.message ?: "Connection failed"
            return@withContext ProxyTestResult(
                success = false,
                proxyEndpoint = socksCfg.maskedEndpoint(),
                hasAuthCredentials = socksCfg.username.isNotBlank(),
                directIp = directIp,
                latencyMs = latencyMs,
                statusMessage = "SOCKS5 handshake failed: $err"
            )
        }

        val proxiedIp = proxiedResult.getOrNull()
        val xtreamBase = publicCfg.resolvedStreamBaseUrl() ?: ControlPlaneConfig.DEFAULT_STREAM_BASE_URL
        var xtreamReachable = false
        var xtreamStatus = "Skipped"
        try {
            val xtreamReq = Request.Builder()
                .url("${xtreamBase.trimEnd('/')}/player_api.php")
                .head()
                .build()
            testProxyClient.newCall(xtreamReq).execute().use { resp ->
                xtreamReachable = resp.code in 200..499
                xtreamStatus = "HTTP ${resp.code}"
            }
        } catch (e: Exception) {
            xtreamReachable = false
            xtreamStatus = e.message ?: "Unreachable"
        }

        ProxyTestResult(
            success = true,
            proxyEndpoint = socksCfg.maskedEndpoint(),
            hasAuthCredentials = socksCfg.username.isNotBlank(),
            directIp = directIp,
            proxiedIp = proxiedIp,
            latencyMs = latencyMs,
            xtreamReachable = xtreamReachable,
            xtreamStatusLabel = xtreamStatus,
            statusMessage = "SOCKS5 connected in ${latencyMs}ms."
        )
    }

    private fun fetchExternalIp(client: OkHttpClient): Result<String> {
        return runCatching {
            val req = Request.Builder()
                .url(IP_CHECK_URL)
                .get()
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                val ip = (obj["ip"] as? JsonPrimitive)?.content?.trim()
                if (ip.isNullOrBlank()) error("Empty IP response") else ip
            }
        }
    }
}
