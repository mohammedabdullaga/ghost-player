package com.eliteprime.app.data.config

import android.content.Context
import android.util.Log
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.ProxyConfig
import com.eliteprime.app.domain.model.ProxyTestResult
import com.eliteprime.app.domain.model.Socks5ProxyConfig
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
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
 * Reads the MeeM TV Control Plane documents from the dedicated **`meem-tv-control`** Firebase project
 * via Firestore REST v1 over direct [OkHttpClient] (`Proxy.NO_PROXY`), keeping the legacy secondary
 * FirebaseApp (`elitprime-a6b59`) dedicated exclusively to Trending and Sports Radar.
 *
 * - `meem_control/public_config`: publicly readable non-secret app config (cached with configurable TTL).
 * - `meem_control/proxy_config`: auth-protected SOCKS5 server & credentials, fetched ONLY using a
 *   verified `meem-tv-control` Firebase Auth ID token (`Authorization: Bearer <idToken>`).
 */
@Singleton
class ControlPlaneRepository @Inject constructor(
    private val okHttpClient: OkHttpClient,
    @param:ApplicationContext private val context: Context,
    private val json: Json
) {
    companion object {
        private const val TAG = "ControlPlaneRepo"
        const val CONTROL_PROJECT_ID = "meem-tv-control"
        private const val COLLECTION_CONTROL = "meem_control"
        private const val DOC_PUBLIC_CONFIG = "public_config"
        private const val DOC_PROXY_CONFIG = "proxy_config"

        const val PUBLIC_CONFIG_REST_URL =
            "https://firestore.googleapis.com/v1/projects/$CONTROL_PROJECT_ID/databases/(default)/documents/$COLLECTION_CONTROL/$DOC_PUBLIC_CONFIG"
        const val PROXY_CONFIG_REST_URL =
            "https://firestore.googleapis.com/v1/projects/$CONTROL_PROJECT_ID/databases/(default)/documents/$COLLECTION_CONTROL/$DOC_PROXY_CONFIG"

        private const val IP_CHECK_URL = "https://api.ipify.org?format=json"

        private const val PREFS_NAME = "meem_control_plane_prefs"
        private const val KEY_CACHED_JSON = "public_config_json_v2"
        private const val KEY_CACHED_AT_MS = "public_config_cached_at_ms_v2"
        private const val KEY_PROXY_JSON = "proxy_config_json_v1"

        const val CACHE_TTL_MS = 15L * 60L * 1000L // Fallback 15 minutes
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

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /** Direct (NO_PROXY) client so Control Plane & Auth fetches never deadlock on a broken SOCKS5 proxy. */
    private val directControlHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    private val _config = MutableStateFlow(loadPersistedConfig())
    val config: StateFlow<ControlPlaneConfig> = _config.asStateFlow()

    private val _proxyConfig = MutableStateFlow(loadPersistedProxyConfig())
    val proxyConfig: StateFlow<Socks5ProxyConfig> = _proxyConfig.asStateFlow()

    private val _proxyAuthWarning = MutableStateFlow<String?>(null)
    val proxyAuthWarning: StateFlow<String?> = _proxyAuthWarning.asStateFlow()

    @Volatile
    private var lastFetchedAtMs: Long = loadPersistedTimestamp()

    fun currentConfig(): ControlPlaneConfig = _config.value
    fun currentProxyConfig(): Socks5ProxyConfig = _proxyConfig.value

    fun triggerBackgroundRefresh(force: Boolean = false, onUpdated: ((ControlPlaneConfig) -> Unit)? = null) {
        repoScope.launch {
            val updated = refresh(force = force)
            onUpdated?.invoke(updated)
        }
    }

    /**
     * Fetches `meem_control/public_config` (and auth-protected `meem_control/proxy_config` when
     * `proxyEnabled` is true or [force] is true) respecting `controlConfigTtlMinutes`.
     */
    suspend fun refresh(force: Boolean = false): ControlPlaneConfig = withContext(Dispatchers.IO) {
        val ttlMs = _config.value.resolvedConfigTtlMs()
        val nowMs = System.currentTimeMillis()
        if (!force && lastFetchedAtMs > 0L && (nowMs - lastFetchedAtMs) < ttlMs) {
            return@withContext _config.value
        }

        refreshMutex.withLock {
            val lockedTtl = _config.value.resolvedConfigTtlMs()
            val lockedNow = System.currentTimeMillis()
            if (!force && lastFetchedAtMs > 0L && (lockedNow - lastFetchedAtMs) < lockedTtl) {
                return@withLock _config.value
            }

            var resolved = _config.value
            try {
                val request = Request.Builder()
                    .url(PUBLIC_CONFIG_REST_URL)
                    .get()
                    .header("Accept", "application/json")
                    .build()

                directControlHttpClient.newCall(request).execute().use { response ->
                    when {
                        response.isSuccessful -> {
                            val body = response.body?.string().orEmpty()
                            val parsed = parseFromFirestoreRestJson(body, json)
                            if (parsed != null) {
                                resolved = parsed
                                _config.value = parsed
                                lastFetchedAtMs = System.currentTimeMillis()
                                persistConfig(parsed, lastFetchedAtMs)
                                Log.i(
                                    TAG,
                                    "Loaded $CONTROL_PROJECT_ID/$COLLECTION_CONTROL/$DOC_PUBLIC_CONFIG: name='${parsed.resolvedDisplayName()}', maintenance=${parsed.maintenanceMode}, proxyEnabled=${parsed.proxyEnabled}, proxyMode=${parsed.resolvedProxyMode()}, vpnGuard=${parsed.vpnGuardEnabled}"
                                )
                            } else {
                                Log.w(TAG, "Empty or unexpected payload from $CONTROL_PROJECT_ID; keeping cached/default config")
                            }
                        }
                        response.code == 404 -> {
                            lastFetchedAtMs = System.currentTimeMillis()
                            Log.d(TAG, "$CONTROL_PROJECT_ID/$COLLECTION_CONTROL/$DOC_PUBLIC_CONFIG does not exist yet (404); using safe local defaults")
                        }
                        else -> {
                            Log.w(TAG, "Failed fetching $CONTROL_PROJECT_ID control config: HTTP ${response.code}; keeping cached/default config")
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Failed fetching $CONTROL_PROJECT_ID control config: ${e.message}; keeping cached/default config")
            }

            // Fetch auth-protected SOCKS5 config when proxy is enabled or explicitly forced
            if (resolved.proxyEnabled || force) {
                refreshProtectedProxyConfigInternal()
            } else {
                _proxyAuthWarning.value = null
            }

            resolved
        }
    }

    /**
     * Fetches auth-protected `meem_control/proxy_config` using a primary `meem-tv-control`
     * Firebase Auth ID token (auto-signing in anonymously if no user is signed in yet).
     */
    private suspend fun refreshProtectedProxyConfigInternal(): Socks5ProxyConfig {
        val idToken = acquirePrimaryAuthIdToken()
        if (idToken.isNullOrBlank()) {
            return _proxyConfig.value
        }

        return try {
            val request = Request.Builder()
                .url(PROXY_CONFIG_REST_URL)
                .get()
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $idToken")
                .build()

            directControlHttpClient.newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> {
                        val body = response.body?.string().orEmpty()
                        val parsed = parseProxyFromFirestoreRestJson(body, json)
                        if (parsed != null) {
                            _proxyConfig.value = parsed
                            _proxyAuthWarning.value = null
                            persistProxyConfig(parsed)
                            Log.i(
                                TAG,
                                "Loaded protected $CONTROL_PROJECT_ID/$COLLECTION_CONTROL/$DOC_PROXY_CONFIG: endpoint=${parsed.maskedEndpoint()}, auth=${parsed.username.isNotBlank()}"
                            )
                            parsed
                        } else {
                            _proxyConfig.value
                        }
                    }
                    response.code == 404 -> {
                        _proxyAuthWarning.value = null
                        Log.d(TAG, "Protected proxy_config not published yet (404)")
                        _proxyConfig.value
                    }
                    response.code == 401 || response.code == 403 -> {
                        val msg = "Auth token rejected for proxy_config (HTTP ${response.code}). Ensure Anonymous sign-in is enabled on meem-tv-control."
                        _proxyAuthWarning.value = msg
                        Log.w(TAG, msg)
                        _proxyConfig.value
                    }
                    else -> {
                        Log.w(TAG, "Failed fetching protected proxy_config: HTTP ${response.code}")
                        _proxyConfig.value
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Failed fetching protected proxy_config: ${e.message}")
            _proxyConfig.value
        }
    }

    private suspend fun acquirePrimaryAuthIdToken(): String? {
        return try {
            val primaryAuth = FirebaseAuth.getInstance()
            val user = primaryAuth.currentUser ?: primaryAuth.signInAnonymously().await().user
            if (user == null) {
                _proxyAuthWarning.value = "Enable Anonymous sign-in in Firebase Console (meem-tv-control -> Authentication -> Sign-in method) to fetch protected SOCKS5 credentials."
                return null
            }
            val token = user.getIdToken(false).await()?.token
            if (token.isNullOrBlank()) {
                _proxyAuthWarning.value = "Unable to obtain Firebase Auth ID token for proxy_config."
            }
            token
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val detail = e.message.orEmpty()
            val friendly = if (detail.contains("restricted to administrators", ignoreCase = true) ||
                detail.contains("OPERATION_NOT_ALLOWED", ignoreCase = true)
            ) {
                "Enable Anonymous sign-in in Firebase Console (meem-tv-control -> Authentication -> Sign-in method) so the app can fetch protected SOCKS5 credentials."
            } else {
                "Primary Firebase Auth error: $detail"
            }
            _proxyAuthWarning.value = friendly
            Log.w(TAG, friendly)
            null
        }
    }

    /**
     * Runs a live 3-step SOCKS5 verification test:
     * 1. Force-refreshes `public_config` and protected `proxy_config` from `meem-tv-control`.
     * 2. Fetches direct external IP (`Proxy.NO_PROXY`).
     * 3. Fetches proxied external IP + latency + Xtream server reachability through the SOCKS5 proxy.
     */
    suspend fun runProxyConnectionTest(): ProxyTestResult = withContext(Dispatchers.IO) {
        val publicCfg = refresh(force = true)
        val socksCfg = _proxyConfig.value
        val authWarning = _proxyAuthWarning.value

        if (!socksCfg.isConfigured()) {
            val message = authWarning
                ?: "No SOCKS5 host/port configured yet. Set SOCKS5 Host & Port in the Control Panel and click Publish Config."
            return@withContext ProxyTestResult(
                success = false,
                proxyEndpoint = "Not configured",
                hasAuthCredentials = false,
                statusMessage = message
            )
        }

        // Apply credentials for RFC 1929 SOCKS5 handshake during the test
        ProxyConfig.host = socksCfg.host
        ProxyConfig.port = socksCfg.port
        ProxyConfig.username = socksCfg.username
        ProxyConfig.password = socksCfg.password
        ProxyConfig.installSocks5Authenticator()

        // Step 1: Direct IP (no proxy)
        val directIp = fetchExternalIp(directControlHttpClient).getOrNull()

        // Step 2: Proxied IP + latency via explicit SOCKS5 proxy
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

        // Step 3: Check Xtream host reachability through the same SOCKS5 proxy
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

        val ipChanged = !proxiedIp.isNullOrBlank() && !directIp.isNullOrBlank() && proxiedIp != directIp
        val statusMsg = when {
            ipChanged -> "Connected! Traffic is routing through SOCKS5 ($directIp -> $proxiedIp) in ${latencyMs}ms."
            !proxiedIp.isNullOrBlank() -> "SOCKS5 responded ($proxiedIp) in ${latencyMs}ms."
            else -> "SOCKS5 connected in ${latencyMs}ms."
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
            statusMessage = statusMsg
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
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                val ip = (obj["ip"] as? JsonPrimitive)?.content?.trim()
                if (ip.isNullOrBlank()) error("Empty IP response") else ip
            }
        }
    }

    private fun loadPersistedConfig(): ControlPlaneConfig {
        val raw = runCatching { prefs.getString(KEY_CACHED_JSON, null) }.getOrNull()
        if (raw.isNullOrBlank()) return ControlPlaneConfig.DEFAULT
        return runCatching { json.decodeFromString<ControlPlaneConfig>(raw) }
            .getOrDefault(ControlPlaneConfig.DEFAULT)
    }

    private fun loadPersistedProxyConfig(): Socks5ProxyConfig {
        val raw = runCatching { prefs.getString(KEY_PROXY_JSON, null) }.getOrNull()
        if (raw.isNullOrBlank()) return Socks5ProxyConfig.EMPTY
        return runCatching { json.decodeFromString<Socks5ProxyConfig>(raw) }
            .getOrDefault(Socks5ProxyConfig.EMPTY)
    }

    private fun loadPersistedTimestamp(): Long {
        return runCatching { prefs.getLong(KEY_CACHED_AT_MS, 0L) }.getOrDefault(0L)
    }

    private fun persistConfig(config: ControlPlaneConfig, fetchedAtMs: Long) {
        runCatching {
            val serialized = json.encodeToString(config)
            prefs.edit()
                .putString(KEY_CACHED_JSON, serialized)
                .putLong(KEY_CACHED_AT_MS, fetchedAtMs)
                .apply()
        }.onFailure { e ->
            Log.w(TAG, "Failed persisting control-plane cache: ${e.message}")
        }
    }

    private fun persistProxyConfig(proxyConfig: Socks5ProxyConfig) {
        runCatching {
            val serialized = json.encodeToString(proxyConfig)
            prefs.edit()
                .putString(KEY_PROXY_JSON, serialized)
                .apply()
        }.onFailure { e ->
            Log.w(TAG, "Failed persisting proxy cache: ${e.message}")
        }
    }
}
