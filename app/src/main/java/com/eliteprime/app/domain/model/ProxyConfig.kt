package com.eliteprime.app.domain.model

import kotlinx.serialization.Serializable
import java.net.Authenticator
import java.net.PasswordAuthentication
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Auth-protected SOCKS5 proxy settings loaded from `meem_control/proxy_config`
 * (never stored in public_config).
 */
@Serializable
data class Socks5ProxyConfig(
    val enabled: Boolean = false,
    val protocol: String = "SOCKS5",
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val password: String = ""
) {
    fun isConfigured(): Boolean =
        host.isNotBlank() &&
            !host.contains('@') &&
            host.none { it.isWhitespace() } &&
            port in 1..65535

    fun maskedEndpoint(): String = if (isConfigured()) "$host:$port" else "Not configured"

    companion object {
        val EMPTY = Socks5ProxyConfig()
    }
}

/**
 * Result of the live in-app SOCKS5 connection verification test.
 */
data class ProxyTestResult(
    val success: Boolean,
    val proxyEndpoint: String,
    val hasAuthCredentials: Boolean,
    val directIp: String? = null,
    val proxiedIp: String? = null,
    val latencyMs: Long? = null,
    val xtreamReachable: Boolean? = null,
    val xtreamStatusLabel: String? = null,
    val statusMessage: String
) {
    val isIpChangedThroughProxy: Boolean
        get() = !proxiedIp.isNullOrBlank() && !directIp.isNullOrBlank() && proxiedIp != directIp
}

/**
 * High-speed volatile runtime state shared across OkHttp's ProxySelector,
 * RFC 1929 SOCKS5 Authenticator, User-Agent interceptor, and VpnSecurityGuard.
 */
object ProxyConfig {
    private val MANDATORY_BYPASS_SUFFIXES = setOf(
        "127.0.0.1",
        "localhost",
        "firestore.googleapis.com",
        "identitytoolkit.googleapis.com",
        "securetoken.googleapis.com",
        "firebaseinstallations.googleapis.com",
        "firebaseremoteconfig.googleapis.com",
        "firebaseapp.com",
        "web.app",
        "workers.dev"
    )

    @Volatile
    var isEnabled: Boolean = false

    @Volatile
    var host: String = ""

    @Volatile
    var port: Int = 1080

    @Volatile
    var username: String = ""

    @Volatile
    var password: String = ""

    @Volatile
    var bypassDomains: Set<String> = emptySet()

    @Volatile
    var defaultUserAgent: String = "ElitPrime"

    @Volatile
    var vpnGuardEnabled: Boolean = true

    private val authenticatorInstalled = AtomicBoolean(false)

    fun isConfigured(): Boolean =
        host.isNotBlank() && port in 1..65535

    /**
     * Returns true when [targetHost] must bypass SOCKS5 so Firebase Auth/Control Plane
     * and configured metadata services never deadlock on a misconfigured proxy.
     */
    fun shouldBypassHost(targetHost: String?): Boolean {
        val normalized = targetHost?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty()) return true
        if (MANDATORY_BYPASS_SUFFIXES.any { suffix ->
                normalized == suffix || normalized.endsWith(".$suffix")
            }
        ) {
            return true
        }
        return bypassDomains.any { domain ->
            domain.isNotBlank() && (normalized == domain || normalized.endsWith(".$domain"))
        }
    }

    /**
     * Installs a JVM-wide [Authenticator] for RFC 1929 SOCKS5 username/password authentication.
     * Java's SocksSocketImpl queries Authenticator.requestPasswordAuthentication for SOCKS5 proxies.
     */
    fun installSocks5Authenticator() {
        if (!authenticatorInstalled.compareAndSet(false, true)) return
        Authenticator.setDefault(object : Authenticator() {
            override fun getPasswordAuthentication(): PasswordAuthentication? {
                val user = username
                val pass = password
                if (user.isBlank() && pass.isBlank()) return null

                val protocol = requestingProtocol.orEmpty()
                val reqHost = requestingHost.orEmpty()
                val matchesProxy =
                    protocol.startsWith("SOCKS", ignoreCase = true) ||
                        (host.isNotBlank() && reqHost.equals(host, ignoreCase = true)) ||
                        (port in 1..65535 && requestingPort == port)

                return if (matchesProxy) {
                    PasswordAuthentication(user, pass.toCharArray())
                } else {
                    null
                }
            }
        })
    }
}
