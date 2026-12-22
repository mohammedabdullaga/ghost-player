package com.eliteprime.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Strongly typed mirror of the single Firestore document `meem_control/public_config`.
 * Every field carries a safe offline fallback so the app works seamlessly without network access
 * or before the admin panel publishes its first document.
 *
 * Security note: NEVER store raw IPTV usernames, passwords, or SOCKS5 credentials in this model.
 * Protected SOCKS5 credentials live separately in auth-protected `meem_control/proxy_config`.
 */
@Serializable
data class ControlPlaneConfig(
    // 1. Host & Stream Routing (never stores raw credentials)
    val xtreamHost: String = DEFAULT_XTREAM_HOST,
    val xtreamPort: Int = DEFAULT_XTREAM_PORT,
    val streamBaseUrl: String = DEFAULT_STREAM_BASE_URL,
    val backupHosts: String = "",

    // 2. Branding & Logo (dynamic in-app overrides with local fallbacks)
    val appDisplayName: String = DEFAULT_APP_DISPLAY_NAME,
    val inAppLogoUrl: String = "",
    val splashLogoUrl: String = "",
    val loginBannerUrl: String = "",
    val primaryAccentHex: String = DEFAULT_PRIMARY_ACCENT_HEX,
    val surfaceColorHex: String = DEFAULT_SURFACE_COLOR_HEX,

    // 3. Maintenance & Banners
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val announcementBanner: String = "",

    // 4. App Updates
    val minSupportedVersionCode: Int = 1,
    val latestVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val releaseNotes: String = "",
    val apkDownloadUrl: String = "",

    // 5. SOCKS5 Proxy Routing Metadata (safe non-secret values only)
    val proxyEnabled: Boolean = false,
    val proxyMode: String = PROXY_MODE_OPTIONAL,
    val proxyBypassDomains: String = DEFAULT_PROXY_BYPASS_DOMAINS,
    val proxyLeaseEndpoint: String = "",

    // 6. Feature Kill-Switches
    val trendingEnabled: Boolean = true,
    val sportsRadarEnabled: Boolean = true,
    val downloadsEnabled: Boolean = true,
    val qrPairingEnabled: Boolean = true,
    val commentaryStudioEnabled: Boolean = true,
    val vpnGuardEnabled: Boolean = true,
    val cloudUserSyncEnabled: Boolean = true,

    // 7. Advanced Playback & Network Defaults
    val defaultUserAgent: String = DEFAULT_USER_AGENT,
    val defaultPlayerEngine: String = "EXO",
    val defaultDecoderMode: String = "AUTO",
    val liveBufferPreset: String = "AUTO",
    val connectTimeoutSec: Int = 60,
    val readTimeoutSec: Int = 600,
    val controlConfigTtlMinutes: Int = 15,

    // 8. Support & Contact Links
    val supportWhatsappNumber: String = DEFAULT_WHATSAPP_NUMBER,
    val supportTelegramUrl: String = "",
    val supportWebsiteUrl: String = "",
    val supportMessage: String = DEFAULT_SUPPORT_MESSAGE
) {
    companion object {
        const val DEFAULT_XTREAM_HOST = "newbh4k.store"
        const val DEFAULT_XTREAM_PORT = 80
        const val DEFAULT_STREAM_BASE_URL = "http://newbh4k.store"
        const val DEFAULT_APP_DISPLAY_NAME = "MeeM TV"
        const val DEFAULT_PRIMARY_ACCENT_HEX = "#00D2C4"
        const val DEFAULT_SURFACE_COLOR_HEX = "#0A1628"
        const val DEFAULT_USER_AGENT = "ElitPrime"
        const val DEFAULT_WHATSAPP_NUMBER = "+97336144009"
        const val DEFAULT_SUPPORT_MESSAGE = "Need help? Contact MeeM TV Support on WhatsApp."

        const val PROXY_MODE_OFF = "off"
        const val PROXY_MODE_OPTIONAL = "optional"
        const val PROXY_MODE_FORCE = "force"

        const val DEFAULT_PROXY_BYPASS_DOMAINS =
            "googleapis.com,firebaseio.com,tmdb.org,themoviedb.org,theintrodb.org,thesportsdb.com,espn.com,espncdn.com"

        val DEFAULT = ControlPlaneConfig()

        private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
        private val HTTP_URL_REGEX = Regex("^https?://[^\\s@]+$", RegexOption.IGNORE_CASE)
        private val HTTPS_URL_REGEX = Regex("^https://[^\\s@]+$", RegexOption.IGNORE_CASE)

        fun isSafeHttpUrl(url: String): Boolean {
            val trimmed = url.trim()
            return trimmed.isNotEmpty() && !trimmed.contains('@') && HTTP_URL_REGEX.matches(trimmed)
        }

        fun isSafeHttpsUrl(url: String): Boolean {
            val trimmed = url.trim()
            return trimmed.isNotEmpty() && !trimmed.contains('@') && HTTPS_URL_REGEX.matches(trimmed)
        }

        fun parseHexColorArgbOrNull(hex: String): Long? {
            val trimmed = hex.trim()
            if (!HEX_COLOR_REGEX.matches(trimmed)) return null
            val rgb = trimmed.substring(1).toLongOrNull(16) ?: return null
            return 0xFF000000L or rgb
        }
    }

    /**
     * Resolves a safe stream/API base URL from `streamBaseUrl` or `xtreamHost` + `xtreamPort`.
     * Returns null if neither is configured safely, letting the caller use hardcoded fallbacks.
     */
    fun resolvedStreamBaseUrl(): String? {
        val candidate = streamBaseUrl.trim().trimEnd('/')
        if (isSafeHttpUrl(candidate)) return candidate

        val host = xtreamHost.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
        if (host.isEmpty() || host.contains('@') || host.any { it.isWhitespace() }) return null

        val scheme = if (xtreamPort == 443) "https" else "http"
        val portSuffix = when {
            xtreamPort <= 0 || xtreamPort == 80 || xtreamPort == 443 -> ""
            xtreamPort in 1..65535 -> ":$xtreamPort"
            else -> ""
        }
        val built = "$scheme://$host$portSuffix"
        return built.takeIf { isSafeHttpUrl(it) }
    }

    /**
     * Parses comma- or newline-separated backup/failover base URLs, rejecting credential-bearing URLs.
     */
    fun resolvedBackupBaseUrls(): List<String> {
        if (backupHosts.isBlank()) return emptyList()
        return backupHosts
            .split(',', '\n', ';')
            .map { it.trim().trimEnd('/') }
            .filter { it.isNotBlank() && !it.contains('@') && it.none { ch -> ch.isWhitespace() } }
            .map { raw ->
                if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                    raw
                } else {
                    "http://$raw"
                }
            }
            .filter { isSafeHttpUrl(it) }
            .distinctBy { it.lowercase() }
    }

    /**
     * Resolves the bare hostname (without scheme, path, or port) for proxy allowlists.
     */
    fun resolvedHostName(): String? {
        val rawHost = xtreamHost.trim()
        if (rawHost.isNotBlank() && !rawHost.contains('@') && rawHost.none { it.isWhitespace() }) {
            val direct = rawHost
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
                .substringBefore(':')
            if (direct.isNotBlank()) return direct
        }

        val rawUrl = streamBaseUrl.trim()
        if (rawUrl.isNotBlank() && !rawUrl.contains('@') && rawUrl.none { it.isWhitespace() }) {
            val fromUrl = rawUrl
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
                .substringBefore(':')
            if (fromUrl.isNotBlank()) return fromUrl
        }
        return null
    }

    fun resolvedProxyBypassDomainSet(): Set<String> {
        val source = proxyBypassDomains.ifBlank { DEFAULT_PROXY_BYPASS_DOMAINS }
        return source
            .split(',', '\n', ';')
            .map { it.trim().lowercase().removePrefix(".") }
            .filter { it.isNotBlank() && it.none { ch -> ch.isWhitespace() } }
            .toSet()
    }

    fun resolvedProxyMode(): String = when (proxyMode.trim().lowercase()) {
        PROXY_MODE_OFF -> PROXY_MODE_OFF
        PROXY_MODE_FORCE -> PROXY_MODE_FORCE
        else -> PROXY_MODE_OPTIONAL
    }

    fun resolvedUserAgent(): String =
        defaultUserAgent.trim().ifBlank { DEFAULT_USER_AGENT }

    fun resolvedDisplayName(): String =
        appDisplayName.trim().ifBlank { DEFAULT_APP_DISPLAY_NAME }

    fun resolvedInAppLogoUrl(): String? =
        inAppLogoUrl.trim().takeIf { isSafeHttpsUrl(it) }

    fun resolvedSplashLogoUrl(): String? =
        splashLogoUrl.trim().takeIf { isSafeHttpsUrl(it) }

    fun resolvedLoginBannerUrl(): String? =
        loginBannerUrl.trim().takeIf { isSafeHttpsUrl(it) }

    fun resolvedProxyLeaseEndpoint(): String? =
        proxyLeaseEndpoint.trim().takeIf { isSafeHttpsUrl(it) }

    fun resolvedWhatsappNumber(): String =
        supportWhatsappNumber.trim()

    fun resolvedWhatsappUrl(): String? {
        val digits = supportWhatsappNumber.filter { it.isDigit() }
        return if (digits.length >= 7) "https://wa.me/$digits" else null
    }

    fun resolvedTelegramUrl(): String? =
        supportTelegramUrl.trim().takeIf { isSafeHttpsUrl(it) }

    fun resolvedWebsiteUrl(): String? =
        supportWebsiteUrl.trim().takeIf { isSafeHttpsUrl(it) }

    fun resolvedConfigTtlMs(): Long =
        controlConfigTtlMinutes.coerceIn(1, 1440).toLong() * 60_000L

    fun primaryAccentColorArgb(): Long? = parseHexColorArgbOrNull(primaryAccentHex)

    fun surfaceColorArgb(): Long? = parseHexColorArgbOrNull(surfaceColorHex)

    /**
     * Converts update fields into [AppUpdateConfig] when a valid newer version or forced
     * min-version gate applies and an HTTPS APK download URL is configured.
     */
    fun toAppUpdateConfigOrNull(currentVersionCode: Int): AppUpdateConfig? {
        val safeApkUrl = apkDownloadUrl.trim().takeIf { isSafeHttpsUrl(it) } ?: return null
        val isBelowMin = minSupportedVersionCode > currentVersionCode
        val hasNewer = latestVersionCode > currentVersionCode
        if (!hasNewer && !isBelowMin) return null

        val targetCode = maxOf(latestVersionCode, minSupportedVersionCode)
        return AppUpdateConfig(
            version_code = targetCode,
            latest_version_code = targetCode,
            version_name = "v$targetCode",
            latest_version_name = "v$targetCode",
            download_url = safeApkUrl,
            apk_url = safeApkUrl,
            force_update = forceUpdate || isBelowMin,
            release_notes = releaseNotes.trim(),
            min_supported_version_code = minSupportedVersionCode
        )
    }
}
