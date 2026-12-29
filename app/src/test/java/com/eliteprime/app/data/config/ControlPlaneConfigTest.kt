package com.eliteprime.app.data.config

import com.eliteprime.app.domain.model.ControlPlaneConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlPlaneConfigTest {

    @Test
    fun `parseFromMap falls back safely on null or empty map`() {
        assertEquals(ControlPlaneConfig.DEFAULT, ControlPlaneRepository.parseFromMap(null))
        assertEquals(ControlPlaneConfig.DEFAULT, ControlPlaneRepository.parseFromMap(emptyMap()))
    }

    @Test
    fun `parseFromMap parses all control plane fields and rejects invalid hex colors`() {
        val raw = mapOf(
            "xtreamHost" to "edge.meem.tv",
            "xtreamPort" to 8080L,
            "streamBaseUrl" to "https://edge.meem.tv:8443",
            "appDisplayName" to "MeeM TV Pro",
            "inAppLogoUrl" to "https://cdn.meem.tv/logo.png",
            "splashLogoUrl" to "https://cdn.meem.tv/splash.png",
            "loginBannerUrl" to "https://cdn.meem.tv/banner.jpg",
            "primaryAccentHex" to "#00E5FF",
            "surfaceColorHex" to "not-a-color",
            "maintenanceMode" to true,
            "maintenanceMessage" to "Scheduled upgrade",
            "announcementBanner" to "New 4K channels live",
            "minSupportedVersionCode" to 10L,
            "latestVersionCode" to 12L,
            "forceUpdate" to true,
            "releaseNotes" to "Faster playback",
            "apkDownloadUrl" to "https://cdn.meem.tv/meem-12.apk",
            "proxyEnabled" to true,
            "proxyLeaseEndpoint" to "https://lease.meem.tv/v1/lease"
        )

        val parsed = ControlPlaneRepository.parseFromMap(raw)
        assertEquals("edge.meem.tv", parsed.xtreamHost)
        assertEquals(8080, parsed.xtreamPort)
        assertEquals("https://edge.meem.tv:8443", parsed.resolvedStreamBaseUrl())
        assertEquals("MeeM TV Pro", parsed.resolvedDisplayName())
        assertEquals("https://cdn.meem.tv/logo.png", parsed.resolvedInAppLogoUrl())
        assertEquals("https://cdn.meem.tv/splash.png", parsed.resolvedSplashLogoUrl())
        assertEquals("https://cdn.meem.tv/banner.jpg", parsed.resolvedLoginBannerUrl())
        assertEquals("#00E5FF", parsed.primaryAccentHex)
        assertEquals(ControlPlaneConfig.DEFAULT_SURFACE_COLOR_HEX, parsed.surfaceColorHex)
        assertTrue(parsed.maintenanceMode)
        assertEquals("Scheduled upgrade", parsed.maintenanceMessage)
        assertEquals("New 4K channels live", parsed.announcementBanner)
        assertTrue(parsed.proxyEnabled)
        assertEquals("https://lease.meem.tv/v1/lease", parsed.resolvedProxyLeaseEndpoint())

        val update = parsed.toAppUpdateConfigOrNull(currentVersionCode = 9)
        assertNotNull(update)
        assertEquals(12, update?.resolvedVersionCode)
        assertTrue(update?.force_update == true)
        assertEquals("https://cdn.meem.tv/meem-12.apk", update?.resolvedApkUrl)
    }

    @Test
    fun `resolvedStreamBaseUrl rejects credential-bearing URLs and builds from host and port`() {
        val unsafe = ControlPlaneConfig(
            xtreamHost = "user:pass@evil.host",
            xtreamPort = 80,
            streamBaseUrl = "http://user:pass@evil.host"
        )
        assertNull(unsafe.resolvedStreamBaseUrl())
        assertNull(unsafe.resolvedHostName())

        val hostOnlyHttp = ControlPlaneConfig(
            xtreamHost = "stream.meem.tv",
            xtreamPort = 8080,
            streamBaseUrl = ""
        )
        assertEquals("http://stream.meem.tv:8080", hostOnlyHttp.resolvedStreamBaseUrl())

        val hostOnlyHttps = ControlPlaneConfig(
            xtreamHost = "stream.meem.tv",
            xtreamPort = 443,
            streamBaseUrl = ""
        )
        assertEquals("https://stream.meem.tv", hostOnlyHttps.resolvedStreamBaseUrl())
    }

    @Test
    fun `toAppUpdateConfigOrNull returns null when up to date or missing https apk url`() {
        val upToDate = ControlPlaneConfig(
            minSupportedVersionCode = 1,
            latestVersionCode = 5,
            apkDownloadUrl = "https://cdn.meem.tv/meem-5.apk"
        )
        assertNull(upToDate.toAppUpdateConfigOrNull(currentVersionCode = 5))

        val insecureApk = ControlPlaneConfig(
            minSupportedVersionCode = 1,
            latestVersionCode = 10,
            apkDownloadUrl = "http://cdn.meem.tv/meem-10.apk"
        )
        assertNull(insecureApk.toAppUpdateConfigOrNull(currentVersionCode = 5))
        assertFalse(ControlPlaneConfig.isSafeHttpsUrl("http://cdn.meem.tv/meem-10.apk"))
    }

    @Test
    fun `parseFromFirestoreRestJson parses Firestore REST v1 document payload`() {
        val restPayload = """
            {
              "name": "projects/meem-tv-control/databases/(default)/documents/meem_control/public_config",
              "fields": {
                "xtreamHost": { "stringValue": "edge.meem.tv" },
                "xtreamPort": { "integerValue": "8080" },
                "streamBaseUrl": { "stringValue": "https://edge.meem.tv:8443" },
                "appDisplayName": { "stringValue": "MeeM TV Live" },
                "inAppLogoUrl": { "stringValue": "https://cdn.meem.tv/logo.png" },
                "primaryAccentHex": { "stringValue": "#00E5FF" },
                "surfaceColorHex": { "stringValue": "#0A1628" },
                "maintenanceMode": { "booleanValue": false },
                "announcementBanner": { "stringValue": "Welcome to MeeM TV" },
                "minSupportedVersionCode": { "integerValue": "1" },
                "latestVersionCode": { "integerValue": "40" },
                "forceUpdate": { "booleanValue": true },
                "apkDownloadUrl": { "stringValue": "https://cdn.meem.tv/meem-40.apk" },
                "proxyEnabled": { "booleanValue": true },
                "proxyLeaseEndpoint": { "stringValue": "https://lease.meem.tv/v1" }
              }
            }
        """.trimIndent()

        val parsed = ControlPlaneRepository.parseFromFirestoreRestJson(restPayload)
        assertNotNull(parsed)
        assertEquals("edge.meem.tv", parsed?.xtreamHost)
        assertEquals(8080, parsed?.xtreamPort)
        assertEquals("https://edge.meem.tv:8443", parsed?.resolvedStreamBaseUrl())
        assertEquals("MeeM TV Live", parsed?.resolvedDisplayName())
        assertEquals("https://cdn.meem.tv/logo.png", parsed?.resolvedInAppLogoUrl())
        assertEquals("Welcome to MeeM TV", parsed?.announcementBanner)
        assertTrue(parsed?.proxyEnabled == true)
        assertEquals("https://lease.meem.tv/v1", parsed?.resolvedProxyLeaseEndpoint())
        assertEquals(40, parsed?.toAppUpdateConfigOrNull(currentVersionCode = 34)?.resolvedVersionCode)
    }

    @Test
    fun `parses expanded control plane fields, backup hosts, kill-switches, and WhatsApp URL`() {
        val raw = mapOf(
            "backupHosts" to "http://b1.meem.tv, b2.meem.tv\nhttp://user:pass@evil.host",
            "proxyEnabled" to true,
            "proxyMode" to "force",
            "proxyBypassDomains" to "tmdb.org, espn.com",
            "trendingEnabled" to false,
            "sportsRadarEnabled" to false,
            "downloadsEnabled" to false,
            "qrPairingEnabled" to false,
            "commentaryStudioEnabled" to false,
            "vpnGuardEnabled" to false,
            "defaultUserAgent" to "MeeMTV/3.5",
            "defaultPlayerEngine" to "VLC",
            "defaultDecoderMode" to "HW",
            "liveBufferPreset" to "HIGH",
            "connectTimeoutSec" to 30L,
            "readTimeoutSec" to 120L,
            "controlConfigTtlMinutes" to 5L,
            "supportWhatsappNumber" to "+97336144009",
            "supportTelegramUrl" to "https://t.me/meemtv",
            "supportWebsiteUrl" to "https://meemtv.app",
            "supportMessage" to "24/7 WhatsApp Support"
        )

        val parsed = ControlPlaneRepository.parseFromMap(raw)
        assertEquals(listOf("http://b1.meem.tv", "http://b2.meem.tv"), parsed.resolvedBackupBaseUrls())
        assertEquals("force", parsed.resolvedProxyMode())
        assertEquals(setOf("tmdb.org", "espn.com"), parsed.resolvedProxyBypassDomainSet())
        assertFalse(parsed.trendingEnabled)
        assertFalse(parsed.sportsRadarEnabled)
        assertFalse(parsed.downloadsEnabled)
        assertFalse(parsed.qrPairingEnabled)
        assertFalse(parsed.commentaryStudioEnabled)
        assertFalse(parsed.vpnGuardEnabled)
        assertEquals("MeeMTV/3.5", parsed.resolvedUserAgent())
        assertEquals("VLC", parsed.defaultPlayerEngine)
        assertEquals("HW", parsed.defaultDecoderMode)
        assertEquals("HIGH", parsed.liveBufferPreset)
        assertEquals(30, parsed.connectTimeoutSec)
        assertEquals(120, parsed.readTimeoutSec)
        assertEquals(5L * 60_000L, parsed.resolvedConfigTtlMs())
        assertEquals("https://wa.me/97336144009", parsed.resolvedWhatsappUrl())
        assertEquals("https://t.me/meemtv", parsed.resolvedTelegramUrl())
        assertEquals("https://meemtv.app", parsed.resolvedWebsiteUrl())
    }

    @Test
    fun `parses protected SOCKS5 proxy config and enforces mandatory Firebase bypass`() {
        val restPayload = """
            {
              "name": "projects/meem-tv-control/databases/(default)/documents/meem_control/proxy_config",
              "fields": {
                "enabled": { "booleanValue": true },
                "protocol": { "stringValue": "SOCKS5" },
                "host": { "stringValue": "proxy.meem.tv" },
                "port": { "integerValue": "1080" },
                "username": { "stringValue": "meem_user" },
                "password": { "stringValue": "s3cr3t!" }
              }
            }
        """.trimIndent()

        val parsed = ControlPlaneRepository.parseProxyFromFirestoreRestJson(restPayload)
        assertNotNull(parsed)
        assertTrue(parsed!!.isConfigured())
        assertEquals("proxy.meem.tv:1080", parsed.maskedEndpoint())
        assertEquals("meem_user", parsed.username)
        assertEquals("s3cr3t!", parsed.password)

        assertTrue(com.eliteprime.app.domain.model.ProxyConfig.shouldBypassHost("firestore.googleapis.com"))
        assertTrue(com.eliteprime.app.domain.model.ProxyConfig.shouldBypassHost("127.0.0.1"))
        assertFalse(com.eliteprime.app.domain.model.ProxyConfig.shouldBypassHost("newbh4k.store"))
    }

    @Test
    fun `parseFromFirestoreRestJson handles maintenance toggle and cleared announcement banner`() {
        val maintenanceOnPayload = """
            {
              "name": "projects/meem-tv-control/databases/(default)/documents/meem_control/public_config",
              "fields": {
                "maintenanceMode": { "booleanValue": true },
                "maintenanceMessage": { "stringValue": "Upgrading edge servers" },
                "announcementBanner": { "stringValue": "   " }
              }
            }
        """.trimIndent()

        val parsedOn = ControlPlaneRepository.parseFromFirestoreRestJson(maintenanceOnPayload)
        assertNotNull(parsedOn)
        assertTrue(parsedOn!!.maintenanceMode)
        assertEquals("Upgrading edge servers", parsedOn.maintenanceMessage)
        assertEquals("", parsedOn.announcementBanner)

        val clearedPayload = """
            {
              "name": "projects/meem-tv-control/databases/(default)/documents/meem_control/public_config",
              "fields": {
                "maintenanceMode": { "booleanValue": false },
                "maintenanceMessage": { "stringValue": "" },
                "announcementBanner": { "stringValue": "" }
              }
            }
        """.trimIndent()

        val parsedCleared = ControlPlaneRepository.parseFromFirestoreRestJson(clearedPayload)
        assertNotNull(parsedCleared)
        assertFalse(parsedCleared!!.maintenanceMode)
        assertEquals("", parsedCleared.maintenanceMessage)
        assertEquals("", parsedCleared.announcementBanner)
    }
}
