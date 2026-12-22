package com.eliteprime.app.data.remote.proxy

import android.util.Log
import com.eliteprime.app.data.config.ControlPlaneRepository
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.domain.model.ControlPlaneConfig
import com.eliteprime.app.domain.model.ProxyConfig
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Controls MeeM TV's SOCKS5 proxy routing (replacing the legacy local ByeDPI daemon)
 * and synchronizes dynamic network/security settings from [ControlPlaneRepository].
 */
@Singleton
class NetworkManager @Inject constructor(
    private val preferenceRepository: PreferenceRepository,
    private val controlPlaneRepository: ControlPlaneRepository,
    private val secureStreamingManager: SecureStreamingManager,
    private val okHttpClient: OkHttpClient
) {
    private val TAG = "NetworkManager"
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var lastAppliedSignature: String = ""

    fun init() {
        Log.i(TAG, "Initializing NetworkManager (SOCKS5 Proxy & Control-Plane Routing Controller)")
        // Ensure legacy ByeDPI daemon stays stopped; routing is now handled via remote SOCKS5.
        runCatching { secureStreamingManager.stopProxy() }
        ProxyConfig.installSocks5Authenticator()

        combine(
            controlPlaneRepository.config,
            controlPlaneRepository.proxyConfig,
            preferenceRepository.isSecureConnectionEnabled
        ) { controlConfig, socksConfig, isUserEnabled ->
            Triple(controlConfig, socksConfig, isUserEnabled)
        }
            .onEach { (controlConfig, socksConfig, isUserEnabled) ->
                // Always apply global non-secret network & security flags immediately
                ProxyConfig.defaultUserAgent = controlConfig.resolvedUserAgent()
                ProxyConfig.vpnGuardEnabled = controlConfig.vpnGuardEnabled
                ProxyConfig.bypassDomains = controlConfig.resolvedProxyBypassDomainSet()

                val mode = controlConfig.resolvedProxyMode()
                val proxyAvailable = controlConfig.proxyEnabled &&
                    mode != ControlPlaneConfig.PROXY_MODE_OFF &&
                    socksConfig.isConfigured()

                val effectiveEnabled = when {
                    !proxyAvailable -> false
                    mode == ControlPlaneConfig.PROXY_MODE_FORCE -> true
                    else -> isUserEnabled
                }

                ProxyConfig.host = socksConfig.host
                ProxyConfig.port = socksConfig.port
                ProxyConfig.username = socksConfig.username
                ProxyConfig.password = socksConfig.password
                ProxyConfig.isEnabled = effectiveEnabled

                val signature = "$effectiveEnabled|${socksConfig.host}:${socksConfig.port}|${socksConfig.username.isNotBlank()}|$mode"
                if (signature != lastAppliedSignature) {
                    lastAppliedSignature = signature
                    // Evict pooled sockets so subsequent requests immediately respect the new SOCKS5 state
                    runCatching { okHttpClient.connectionPool.evictAll() }
                    val logMsg = "SOCKS5 state: available=$proxyAvailable, mode=$mode, user=$isUserEnabled, effective=$effectiveEnabled, endpoint=${socksConfig.maskedEndpoint()}, auth=${socksConfig.username.isNotBlank()}, vpnGuard=${controlConfig.vpnGuardEnabled}"
                    Log.i(TAG, logMsg)
                    runCatching { FirebaseCrashlytics.getInstance().log(logMsg) }
                }
            }
            .launchIn(scope)
    }

    fun onConfigUpdated() {
        runCatching { okHttpClient.connectionPool.evictAll() }
    }
}
