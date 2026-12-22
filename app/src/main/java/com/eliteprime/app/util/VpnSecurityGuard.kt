package com.eliteprime.app.util

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import java.net.NetworkInterface
import java.util.Collections

object VpnSecurityGuard {

    // Short TTL caches prevent Binder IPC storms (11+ PackageManager calls per poster image)
    // while keeping VPN and packet-sniffer enforcement continuously active.
    private const val VPN_CACHE_TTL_MS = 2_000L
    private const val SNIFFER_CACHE_TTL_MS = 15_000L

    @Volatile
    private var cachedVpnActive: Boolean = false
    @Volatile
    private var lastVpnCheckMs: Long = 0L

    @Volatile
    private var cachedSnifferInstalled: Boolean = false
    @Volatile
    private var lastSnifferCheckMs: Long = 0L

    // Comprehensive list of known packet sniffers and MITM inspection apps
    private val KNOWN_SNIFFER_PACKAGES = listOf(
        "com.guoshi.httpcanary",          // HTTPCanary
        "com.guoshi.httpcanary.premium",  // HTTPCanary Premium
        "app.packetcapture",             // Packet Capture
        "com.minhui.networkcapture",     // Network Capture / HttpCanary alternative
        "com.evbadroid.proxyserver",      // Android Proxy Server
        "com.charles.proxy",              // Charles Proxy Client
        "com.proxyman.android",           // Proxyman
        "com.fiddler.android",            // Fiddler
        "org.pcap4j",                     // PCAP tools
        "com.egorovandrey.pcapremote",    // PCAP Remote
        "com.solons9.pcapdroid"           // PCAPdroid
    )

    private val FALLBACK_VPN_INTERFACE_REGEX = Regex("^(tun|tap|wg|utun)\\d+$")

    /**
     * Checks if an active system/app VPN transport is present via ConnectivityManager.
     * Avoids false positives from Wi-Fi Direct (p2p0), VoWiFi, or ISP WAN adapters.
     */
    fun isVpnActive(context: Context): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (lastVpnCheckMs != 0L && (now - lastVpnCheckMs) < VPN_CACHE_TTL_MS) {
            return cachedVpnActive
        }

        val detected = evaluateVpnActive(context)
        cachedVpnActive = detected
        lastVpnCheckMs = now
        return detected
    }

    private fun evaluateVpnActive(context: Context): Boolean {
        try {
            val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (connectivityManager != null) {
                val activeNetwork = connectivityManager.activeNetwork
                if (activeNetwork != null) {
                    val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
                    if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        return true
                    }
                }
                @Suppress("DEPRECATION")
                for (network in connectivityManager.allNetworks) {
                    val capabilities = connectivityManager.getNetworkCapabilities(network)
                    if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        return true
                    }
                }
                return false
            }
        } catch (_: Exception) {}

        // Fallback only if ConnectivityManager is unavailable or failed
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (networkInterface in interfaces) {
                if (networkInterface.isUp && !networkInterface.isLoopback && networkInterface.interfaceAddresses.isNotEmpty()) {
                    val name = networkInterface.name.lowercase()
                    if (FALLBACK_VPN_INTERFACE_REGEX.matches(name)) {
                        return true
                    }
                }
            }
        } catch (_: Exception) {}

        return false
    }

    /**
     * Checks if any known sniffing or traffic capture apps are installed on the device.
     */
    fun areSnifferToolsInstalled(context: Context): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (lastSnifferCheckMs != 0L && (now - lastSnifferCheckMs) < SNIFFER_CACHE_TTL_MS) {
            return cachedSnifferInstalled
        }

        val detected = evaluateSnifferToolsInstalled(context)
        cachedSnifferInstalled = detected
        lastSnifferCheckMs = now
        return detected
    }

    private fun evaluateSnifferToolsInstalled(context: Context): Boolean {
        val pm = context.packageManager
        for (packageName in KNOWN_SNIFFER_PACKAGES) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(packageName, 0)
                }
                return true
            } catch (_: PackageManager.NameNotFoundException) {
            } catch (_: Exception) {}
        }
        return false
    }

    /**
     * Master security check to call before starting any stream connection.
     * Respects the remote `vpnGuardEnabled` kill-switch from the Control Panel.
     */
    fun isSecurityViolated(context: Context): Boolean {
        if (!com.eliteprime.app.domain.model.ProxyConfig.vpnGuardEnabled) {
            return false
        }
        return isVpnActive(context) || areSnifferToolsInstalled(context)
    }
}
