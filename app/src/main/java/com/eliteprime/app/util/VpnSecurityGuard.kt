package com.eliteprime.app.util

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import java.net.NetworkInterface
import java.util.Collections

object VpnSecurityGuard {

    // Comprehensive list of known packet sniffers, proxies, and MITM inspection apps
    private val KNOWN_SNIFFER_PACKAGES = listOf(
        "com.guoshi.httpcanary",          // HTTPCanary
        "com.guoshi.httpcanary.premium",  // HTTPCanary Premium
        "app.packetcapture",             // Packet Capture
        "com.minhui.networkcapture",     // Network Capture / HttpCanary alternative
        "app.greyshirts.firewall",       // NetGuard
        "com.evbadroid.proxyserver",      // Android Proxy Server
        "com.charles.proxy",              // Charles Proxy Client
        "com.proxyman.android",           // Proxyman
        "com.fiddler.android",            // Fiddler
        "org.pcap4j",                     // PCAP tools
        "com.egorovandrey.pcapremote",    // PCAP Remote
        "com.solons9.pcapdroid",          // PCAPdroid
        "com.v2ray.ang",                  // V2Ray / Proxy Tools
        "com.github.shadowsocks",         // Shadowsocks
        "org.outline.android.client"      // Outline VPN / Proxy Inspector
    )

    /**
     * Checks if an active system VPN transport is present or if tun/ppp/tap interface exists.
     */
    fun isVpnActive(context: Context): Boolean {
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
            }
        } catch (_: Exception) {}

        // Secondary Fallback Check: Inspect active network interfaces for tun/ppp/tap adapters
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (networkInterface in interfaces) {
                if (networkInterface.isUp) {
                    val name = networkInterface.name.lowercase()
                    if (name.contains("tun") || name.contains("ppp") || name.contains("p2p") || name.contains("tap")) {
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
     */
    fun isSecurityViolated(context: Context): Boolean {
        return isVpnActive(context) || areSnifferToolsInstalled(context)
    }
}
