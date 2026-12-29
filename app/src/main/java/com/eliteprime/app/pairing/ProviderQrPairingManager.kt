package com.eliteprime.app.pairing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.eliteprime.app.data.repository.XtreamRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.EnumMap
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PAIRING_SESSION_MS = 5 * 60 * 1_000L
private const val PAIRING_QR_SIZE = 384
private const val MAX_FORM_BYTES = 24 * 1024
private const val TAG = "ProviderQrPairing"

@Singleton
class ProviderQrPairingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val xtreamRepository: XtreamRepository,
    private val cloudflareConfigRepository: com.eliteprime.app.data.config.CloudflareConfigRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val secureRandom = SecureRandom()
    private val _state = MutableStateFlow(ProviderQrPairingState())
    val state: StateFlow<ProviderQrPairingState> = _state.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var timeoutJob: Job? = null
    private var activeToken: String? = null
    private var activeExpiresAtMs: Long = 0L

    suspend fun startPairing() {
        stopPairing()
        val host = resolveLanIpv4Address()
        if (host.isNullOrBlank()) {
            _state.value = ProviderQrPairingState(
                status = ProviderQrPairingStatus.ERROR,
                message = "Could not find a Wi-Fi/LAN IP address. Make sure the TV is connected to your network."
            )
            return
        }

        val socket = runCatching { ServerSocket(0, 8) }.getOrElse { error ->
            _state.value = ProviderQrPairingState(
                status = ProviderQrPairingStatus.ERROR,
                message = "Could not start pairing server: ${error.message ?: "unknown error"}"
            )
            return
        }
        val token = generateToken()
        val port = socket.localPort
        val url = "http://$host:$port/pair?t=$token"
        val expiresAt = System.currentTimeMillis() + PAIRING_SESSION_MS

        serverSocket = socket
        activeToken = token
        activeExpiresAtMs = expiresAt
        _state.value = ProviderQrPairingState(
            status = ProviderQrPairingStatus.READY,
            url = url,
            qrBitmap = createQrBitmap(url),
            expiresAtMs = expiresAt,
            message = "Scan from a phone on the same Wi-Fi."
        )

        acceptJob = scope.launch {
            acceptLoop(socket)
        }
        timeoutJob = scope.launch {
            delay(PAIRING_SESSION_MS)
            if (_state.value.status == ProviderQrPairingStatus.READY) {
                Log.i(TAG, "Pairing session expired. Auto-renewing QR code...")
                startPairing()
            }
        }
    }

    suspend fun stopPairing(message: String? = null) {
        val oldAcceptJob = acceptJob
        val oldTimeoutJob = timeoutJob
        acceptJob = null
        timeoutJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeToken = null
        activeExpiresAtMs = 0L
        if (oldAcceptJob != null) runCatching { oldAcceptJob.cancelAndJoin() }
        if (oldTimeoutJob != null) runCatching { oldTimeoutJob.cancel() }
        
        _state.value = ProviderQrPairingState(
            status = if (message == null) ProviderQrPairingStatus.IDLE else ProviderQrPairingStatus.ERROR,
            message = message
        )
    }

    private suspend fun acceptLoop(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            scope.launch {
                runCatching {
                    handleClient(client)
                }.onFailure { error ->
                    Log.w(TAG, "Pairing client request failed", error)
                    runCatching { client.close() }
                }
            }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
            val firstLine = reader.readLine() ?: return
            val parts = firstLine.split(' ')
            if (parts.size < 2) {
                writeResponse(client.getOutputStream(), 400, "text/plain", "Bad request")
                return
            }
            val method = parts[0].uppercase(Locale.US)
            val pathAndQuery = parts[1]
            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                val key = line.substringBefore(':', "").trim().lowercase(Locale.US)
                val value = line.substringAfter(':', "").trim()
                if (key.isNotBlank()) headers[key] = value
            }

            when {
                method == "GET" && pathAndQuery.startsWith("/pair") -> {
                    val token = queryParams(pathAndQuery)["t"]
                    if (!isTokenValid(token)) {
                        writeHtml(client.getOutputStream(), 403, errorPage("Pairing link expired or invalid. Start a new QR session on the TV."))
                    } else {
                        writeHtml(client.getOutputStream(), 200, formPage(token.orEmpty()))
                    }
                }
                method == "POST" && pathAndQuery.startsWith("/submit") -> {
                    val length = headers["content-length"]?.toIntOrNull()?.coerceAtMost(MAX_FORM_BYTES) ?: 0
                    val body = CharArray(length)
                    var read = 0
                    while (read < length) {
                        val count = reader.read(body, read, length - read)
                        if (count <= 0) break
                        read += count
                    }
                    val form = parseForm(String(body, 0, read))
                    val token = form["token"]
                    if (!isTokenValid(token)) {
                        writeHtml(client.getOutputStream(), 403, errorPage("Pairing session expired. Start a new QR session on the TV."))
                        return
                    }

                    val username = form["username"].orEmpty()
                    val password = form["password"].orEmpty()

                    if (username.isBlank() || password.isBlank()) {
                        writeHtml(client.getOutputStream(), 400, errorPage("Please enter both username and password."))
                        return
                    }

                    _state.value = _state.value.copy(
                        status = ProviderQrPairingStatus.RECEIVING,
                        message = "Phone submitted provider details. Validating..."
                    )

                    scope.launch {
                        val success = xtreamRepository.login(username, password)
                        if (success) {
                            val activeAppName = cloudflareConfigRepository.currentAppName()
                            _state.value = _state.value.copy(
                                status = ProviderQrPairingStatus.COMPLETE,
                                message = "Provider added from phone: $activeAppName",
                                username = username,
                                password = password
                            )
                        } else {
                            _state.value = _state.value.copy(
                                status = ProviderQrPairingStatus.READY,
                                message = "Login failed. Please check your credentials."
                            )
                        }
                    }

                    writeHtml(client.getOutputStream(), 200, successPage())
                }
                else -> writeResponse(client.getOutputStream(), 404, "text/plain", "Not found")
            }
        }
    }

    private fun isTokenValid(token: String?): Boolean =
        token != null && token == activeToken && System.currentTimeMillis() < activeExpiresAtMs

    private fun generateToken(): String {
        val bytes = ByteArray(12)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun createQrBitmap(value: String): Bitmap {
        val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
        hints[EncodeHintType.MARGIN] = 1
        val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, PAIRING_QR_SIZE, PAIRING_QR_SIZE, hints)
        val pixels = IntArray(PAIRING_QR_SIZE * PAIRING_QR_SIZE)
        for (y in 0 until PAIRING_QR_SIZE) {
            for (x in 0 until PAIRING_QR_SIZE) {
                pixels[y * PAIRING_QR_SIZE + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(PAIRING_QR_SIZE, PAIRING_QR_SIZE, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, PAIRING_QR_SIZE, 0, 0, PAIRING_QR_SIZE, PAIRING_QR_SIZE)
        }
    }

    private fun resolveLanIpv4Address(): String? {
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = connectivity?.activeNetwork
        val activeIp = activeNetwork
            ?.let(connectivity::getLinkProperties)
            ?.linkAddresses
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress
        if (!activeIp.isNullOrBlank()) return activeIp

        return NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList().asSequence() }
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }
            .firstOrNull { !it.startsWith("127.") }
    }

    private fun queryParams(pathAndQuery: String): Map<String, String> =
        pathAndQuery.substringAfter('?', "").takeIf { it.isNotBlank() }?.let(::parseForm) ?: emptyMap()

    private fun parseForm(body: String): Map<String, String> =
        body.split('&').mapNotNull { part ->
            if (part.isBlank()) return@mapNotNull null
            val key = decode(part.substringBefore('=', ""))
            val value = decode(part.substringAfter('=', ""))
            key to value
        }.toMap()

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    } catch (e: Exception) {
        value
    }

    private fun writeHtml(output: OutputStream, status: Int, html: String) {
        writeResponse(output, status, "text/html; charset=utf-8", html)
    }

    private fun writeResponse(output: OutputStream, status: Int, contentType: String, body: String) {
        val statusText = when (status) {
            200 -> "OK"; 400 -> "Bad Request"; 403 -> "Forbidden"; 404 -> "Not Found"; else -> "OK"
        }
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val header = ("HTTP/1.1 $status $statusText\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n").toByteArray(StandardCharsets.UTF_8)
        runCatching {
            output.write(header)
            output.write(bytes)
            output.flush()
        }
    }

    private fun isArabicLocale(): Boolean {
        val lang = AppCompatDelegate.getApplicationLocales()[0]?.language
            ?: context.resources.configuration.locales[0]?.language
            ?: Locale.getDefault().language
        return lang.equals("ar", ignoreCase = true)
    }

    private fun brandWordmarkHtml(appName: String): String {
        val parts = appName.trim().split(" ", limit = 2)
        val first = parts.firstOrNull().orEmpty().escapeHtml()
        val rest = parts.getOrNull(1)?.trim().orEmpty().escapeHtml()
        return if (rest.isNotBlank()) "$first <span>$rest</span>" else first
    }

    private fun formPage(token: String): String {
        val brandConfig = cloudflareConfigRepository.currentConfig()
        val appName = brandConfig.resolvedAppName()
        val appNameHtml = appName.escapeHtml()
        val brandMarkHtml = brandConfig.resolvedBrandMonogram().escapeHtml()
        val brandWordmark = brandWordmarkHtml(appName)
        val theme = brandConfig.theme.sanitized()
        val bgHex = theme.backgroundHex
        val surfaceHex = theme.surfaceHex
        val primaryHex = theme.primaryHex
        val secondaryHex = theme.secondaryHex

        val isAr = isArabicLocale()
        val htmlLang = if (isAr) "ar" else "en"
        val htmlDir = if (isAr) "rtl" else "ltr"
        val pageTitle = if (isAr) "$appNameHtml — إقران التلفزيون" else "$appNameHtml — TV Sign-In"
        val statusPill = if (isAr) "التلفزيون جاهز · الشبكة المحلية" else "TV Ready · Local Wi-Fi"
        val heading = if (isAr) "تسجيل الدخول على التلفزيون" else "Sign in on your TV"
        val subtitle = if (isAr) "أدخل بيانات اشتراكك لإرسالها مباشرة إلى شاشة التلفزيون بأمان." else "Enter your account credentials to send them directly to your TV."
        val usernameLabel = if (isAr) "اسم المستخدم" else "Username"
        val usernameHint = if (isAr) "أدخل اسم المستخدم" else "Enter username"
        val passwordLabel = if (isAr) "كلمة المرور" else "Password"
        val passwordHint = if (isAr) "أدخل كلمة المرور" else "Enter password"
        val submitText = if (isAr) "إرسال إلى التلفزيون" else "Continue on TV"
        val submittingText = if (isAr) "جارٍ الإرسال إلى التلفزيون…" else "Sending to TV…"
        val securityHint = if (isAr) "اتصال محلي مباشر — لا تغادر بياناتك شبكة Wi-Fi الخاصة بك." else "Direct local transfer — your credentials stay on your Wi-Fi network."
        val noSubTitle = if (isAr) "ليس لديك اشتراك بعد؟" else "Don't have a subscription yet?"
        val noSubDesc = if (isAr) "تواصل مع الموزع الخاص بك لتفعيل حسابك" else "Contact your provider to activate your account"
        val togglePassLabel = if (isAr) "إظهار أو إخفاء كلمة المرور" else "Toggle password visibility"

        return """
        <!doctype html>
        <html lang="$htmlLang" dir="$htmlDir">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
          <meta name="theme-color" content="$bgHex">
          <title>$pageTitle</title>
          <style>
            :root {
              --bg: $bgHex;
              --surface: $surfaceHex;
              --surface-2: $bgHex;
              --border: rgba(255, 255, 255, 0.09);
              --border-focus: $primaryHex;
              --accent: $primaryHex;
              --accent-bright: $secondaryHex;
              --accent-soft: ${primaryHex}22;
              --ink-on-accent: #041314;
              --text-1: #F4F7FB;
              --text-2: #9AA7BC;
              --text-3: #647289;
              --success: #34D399;
            }
            * { box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }
            html, body { height: 100%; }
            body {
              font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "SF Pro Display", "Cairo", Roboto, sans-serif;
              background:
                radial-gradient(ellipse 80% 45% at 50% -10%, rgba(0, 210, 196, 0.16), transparent 65%),
                radial-gradient(circle at 85% 95%, rgba(0, 140, 180, 0.08), transparent 45%),
                var(--bg);
              color: var(--text-1);
              min-height: 100dvh;
              display: flex;
              flex-direction: column;
              justify-content: center;
              align-items: center;
              padding: 24px 18px;
            }
            .shell {
              width: 100%;
              max-width: 420px;
              display: flex;
              flex-direction: column;
              gap: 16px;
            }
            .brand-bar {
              display: flex;
              align-items: center;
              justify-content: space-between;
              padding: 0 4px;
            }
            .brand {
              display: flex;
              align-items: center;
              gap: 9px;
              font-size: 20px;
              font-weight: 800;
              letter-spacing: -0.3px;
            }
            .brand-mark {
              width: 28px;
              height: 28px;
              border-radius: 9px;
              background: linear-gradient(135deg, var(--accent) 0%, #0EA5A0 100%);
              color: var(--ink-on-accent);
              display: grid;
              place-items: center;
              font-size: 14px;
              font-weight: 900;
              box-shadow: 0 4px 14px rgba(0, 210, 196, 0.28);
            }
            .brand span { color: var(--accent); }
            .status-pill {
              display: inline-flex;
              align-items: center;
              gap: 7px;
              padding: 5px 11px;
              border-radius: 999px;
              background: rgba(52, 211, 153, 0.1);
              border: 1px solid rgba(52, 211, 153, 0.25);
              color: var(--success);
              font-size: 11px;
              font-weight: 700;
              letter-spacing: 0.1px;
            }
            .dot {
              width: 6px;
              height: 6px;
              border-radius: 50%;
              background: var(--success);
              box-shadow: 0 0 8px var(--success);
              animation: pulse 2s ease-in-out infinite;
            }
            @keyframes pulse {
              0%, 100% { opacity: 1; transform: scale(1); }
              50% { opacity: 0.45; transform: scale(0.85); }
            }
            .card {
              background: var(--surface);
              border: 1px solid var(--border);
              border-radius: 22px;
              padding: 26px 22px 22px;
              box-shadow: 0 24px 60px rgba(0, 0, 0, 0.55);
            }
            .header { margin-bottom: 22px; }
            .header h1 {
              font-size: 21px;
              font-weight: 750;
              letter-spacing: -0.3px;
              color: var(--text-1);
              margin-bottom: 6px;
            }
            .header p {
              font-size: 13px;
              line-height: 1.55;
              color: var(--text-2);
            }
            .field { margin-bottom: 16px; }
            .field label {
              display: block;
              font-size: 12px;
              font-weight: 600;
              color: var(--text-2);
              margin-bottom: 7px;
            }
            .input-wrap {
              position: relative;
              display: flex;
              align-items: center;
            }
            .input-icon {
              position: absolute;
              inset-inline-start: 14px;
              width: 17px;
              height: 17px;
              color: var(--text-3);
              pointer-events: none;
              transition: color 0.2s ease;
            }
            .input-wrap input {
              width: 100%;
              height: 50px;
              padding-inline-start: 42px;
              padding-inline-end: 14px;
              background: var(--surface-2);
              border: 1.25px solid var(--border);
              border-radius: 14px;
              color: var(--text-1);
              font-size: 15px;
              font-weight: 500;
              transition: border-color 0.18s ease, box-shadow 0.18s ease, background 0.18s ease;
            }
            .input-wrap.has-toggle input {
              padding-inline-end: 46px;
            }
            .input-wrap input::placeholder { color: var(--text-3); }
            .input-wrap input:focus {
              outline: none;
              border-color: var(--border-focus);
              background: #0E1522;
              box-shadow: 0 0 0 3px rgba(0, 210, 196, 0.16);
            }
            .input-wrap:focus-within .input-icon { color: var(--accent); }
            .eye-btn {
              position: absolute;
              inset-inline-end: 8px;
              width: 34px;
              height: 34px;
              border: 0;
              border-radius: 10px;
              background: transparent;
              color: var(--text-3);
              display: grid;
              place-items: center;
              cursor: pointer;
              transition: color 0.15s ease, background 0.15s ease;
            }
            .eye-btn:hover, .eye-btn:focus-visible {
              color: var(--text-1);
              background: rgba(255, 255, 255, 0.06);
              outline: none;
            }
            .btn-submit {
              width: 100%;
              height: 50px;
              margin-top: 8px;
              border: 0;
              border-radius: 999px;
              background: var(--accent);
              color: var(--ink-on-accent);
              font-size: 15px;
              font-weight: 800;
              letter-spacing: 0.1px;
              cursor: pointer;
              display: inline-flex;
              align-items: center;
              justify-content: center;
              gap: 8px;
              box-shadow: 0 10px 26px rgba(0, 210, 196, 0.24);
              transition: background 0.18s ease, transform 0.12s ease, opacity 0.18s ease;
            }
            .btn-submit:hover { background: var(--accent-bright); }
            .btn-submit:active { transform: scale(0.985); }
            .btn-submit:disabled { opacity: 0.72; cursor: wait; }
            .spinner {
              display: none;
              width: 16px;
              height: 16px;
              border: 2.2px solid rgba(4, 19, 20, 0.28);
              border-top-color: var(--ink-on-accent);
              border-radius: 50%;
              animation: spin 0.75s linear infinite;
            }
            .btn-submit.loading .spinner { display: inline-block; }
            .btn-submit.loading .btn-arrow { display: none; }
            @keyframes spin { to { transform: rotate(360deg); } }
            .security-note {
              margin-top: 16px;
              display: flex;
              align-items: center;
              justify-content: center;
              gap: 7px;
              color: var(--text-3);
              font-size: 11.5px;
              line-height: 1.45;
              text-align: center;
            }
            .security-note svg {
              width: 14px;
              height: 14px;
              flex-shrink: 0;
              color: var(--accent);
            }
            .footer-card {
              background: rgba(19, 25, 38, 0.65);
              border: 1px solid var(--border);
              border-radius: 16px;
              padding: 14px 16px;
              display: flex;
              align-items: center;
              gap: 12px;
            }
            .footer-icon {
              width: 34px;
              height: 34px;
              border-radius: 10px;
              background: var(--accent-soft);
              color: var(--accent);
              display: grid;
              place-items: center;
              flex-shrink: 0;
            }
            .footer-title {
              font-size: 12.5px;
              font-weight: 700;
              color: var(--text-1);
              margin-bottom: 2px;
            }
            .footer-desc {
              font-size: 11.5px;
              color: var(--text-3);
              line-height: 1.4;
            }
          </style>
        </head>
        <body>
        <div class="shell">
          <div class="brand-bar">
            <div class="brand">
              <div class="brand-mark">$brandMarkHtml</div>
              <div>$brandWordmark</div>
            </div>
            <div class="status-pill"><span class="dot"></span>$statusPill</div>
          </div>

          <main class="card">
            <div class="header">
              <h1>$heading</h1>
              <p>$subtitle</p>
            </div>

            <form id="pairForm" method="post" action="/submit">
              <input type="hidden" name="token" value="${token.escapeHtml()}">

              <div class="field">
                <label for="username">$usernameLabel</label>
                <div class="input-wrap">
                  <svg class="input-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>
                  </svg>
                  <input id="username" name="username" autocomplete="username" autocapitalize="none" autocorrect="off" spellcheck="false" placeholder="$usernameHint" required>
                </div>
              </div>

              <div class="field">
                <label for="password">$passwordLabel</label>
                <div class="input-wrap has-toggle">
                  <svg class="input-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <rect x="3" y="11" width="18" height="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>
                  </svg>
                  <input id="password" name="password" type="password" autocomplete="current-password" placeholder="$passwordHint" required>
                  <button type="button" class="eye-btn" id="togglePass" aria-label="$togglePassLabel">
                    <svg id="eyeIcon" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                      <path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/>
                    </svg>
                  </button>
                </div>
              </div>

              <button type="submit" id="submitBtn" class="btn-submit">
                <span class="spinner" aria-hidden="true"></span>
                <span id="submitLabel">$submitText</span>
                <svg class="btn-arrow" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M22 2 11 13"/><path d="m22 2-7 20-4-9-9-4 20-7z"/>
                </svg>
              </button>

              <div class="security-note">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/><path d="m9 12 2 2 4-4"/>
                </svg>
                <span>$securityHint</span>
              </div>
            </form>
          </main>

          <div class="footer-card">
            <div class="footer-icon">
              <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>
              </svg>
            </div>
            <div>
              <div class="footer-title">$noSubTitle</div>
              <div class="footer-desc">$noSubDesc</div>
            </div>
          </div>
        </div>
        <script>
          (function() {
            var passInput = document.getElementById('password');
            var toggleBtn = document.getElementById('togglePass');
            var eyeIcon = document.getElementById('eyeIcon');
            if (toggleBtn && passInput) {
              toggleBtn.addEventListener('click', function() {
                var hidden = passInput.type === 'password';
                passInput.type = hidden ? 'text' : 'password';
                eyeIcon.innerHTML = hidden
                  ? '<path d="M17.94 17.94A10.07 10.07 0 0 1 12 20c-7 0-11-8-11-8a18.45 18.45 0 0 1 5.06-5.94"/><path d="M9.9 4.24A9.12 9.12 0 0 1 12 4c7 0 11 8 11 8a18.5 18.5 0 0 1-2.16 3.19"/><line x1="1" y1="1" x2="23" y2="23"/>'
                  : '<path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/>';
              });
            }
            var form = document.getElementById('pairForm');
            var btn = document.getElementById('submitBtn');
            var label = document.getElementById('submitLabel');
            if (form && btn && label) {
              form.addEventListener('submit', function() {
                btn.disabled = true;
                btn.classList.add('loading');
                label.textContent = "$submittingText";
              });
            }
          })();
        </script>
        </body>
        </html>
    """.trimIndent()
    }

    private fun successPage(): String {
        val brandConfig = cloudflareConfigRepository.currentConfig()
        val appName = brandConfig.resolvedAppName()
        val appNameHtml = appName.escapeHtml()
        val brandWordmark = brandWordmarkHtml(appName)
        val theme = brandConfig.theme.sanitized()
        val bgHex = theme.backgroundHex
        val surfaceHex = theme.surfaceHex
        val primaryHex = theme.primaryHex

        val isAr = isArabicLocale()
        val htmlLang = if (isAr) "ar" else "en"
        val htmlDir = if (isAr) "rtl" else "ltr"
        val pageTitle = if (isAr) "$appNameHtml — تم الإرسال بنجاح" else "$appNameHtml — Sent to TV"
        val heading = if (isAr) "تم الإرسال إلى التلفزيون" else "Sent to your TV"
        val bodyText = if (isAr) "تم استلام بيانات حسابك بنجاح. تابع شاشة التلفزيون لإكمال المزامنة والبدء بالمشاهدة." else "Your credentials were received securely. Look up at your TV screen to finish syncing."
        val closeHint = if (isAr) "يمكنك إغلاق هذه الصفحة الآن." else "You can safely close this browser tab."
        return """
        <!doctype html>
        <html lang="$htmlLang" dir="$htmlDir">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
          <meta name="theme-color" content="$bgHex">
          <title>$pageTitle</title>
          <style>
            * { box-sizing: border-box; margin: 0; padding: 0; }
            body {
              font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "SF Pro Display", "Cairo", Roboto, sans-serif;
              background:
                radial-gradient(ellipse 75% 45% at 50% -10%, rgba(52, 211, 153, 0.16), transparent 65%),
                $bgHex;
              color: #F4F7FB;
              min-height: 100dvh;
              display: flex;
              align-items: center;
              justify-content: center;
              padding: 24px 18px;
            }
            .card {
              max-width: 400px;
              width: 100%;
              background: $surfaceHex;
              border: 1px solid rgba(52, 211, 153, 0.26);
              border-radius: 22px;
              padding: 36px 26px 28px;
              text-align: center;
              box-shadow: 0 24px 60px rgba(0, 0, 0, 0.55);
            }
            .brand {
              font-size: 16px;
              font-weight: 800;
              color: #9AA7BC;
              margin-bottom: 24px;
              letter-spacing: -0.2px;
            }
            .brand span { color: $primaryHex; }
            .icon-wrap {
              width: 68px;
              height: 68px;
              margin: 0 auto 20px;
              border-radius: 50%;
              background: rgba(52, 211, 153, 0.12);
              border: 1.5px solid rgba(52, 211, 153, 0.35);
              color: #34D399;
              display: grid;
              place-items: center;
              animation: pop 0.35s cubic-bezier(0.22, 1, 0.36, 1);
            }
            @keyframes pop {
              from { transform: scale(0.75); opacity: 0; }
              to { transform: scale(1); opacity: 1; }
            }
            h1 {
              font-size: 22px;
              font-weight: 750;
              color: #F4F7FB;
              margin-bottom: 10px;
              letter-spacing: -0.2px;
            }
            p {
              color: #9AA7BC;
              line-height: 1.6;
              font-size: 14px;
            }
            .divider {
              height: 1px;
              background: rgba(255, 255, 255, 0.07);
              margin: 22px 0 14px;
            }
            .hint {
              font-size: 12px;
              color: #647289;
            }
          </style>
        </head>
        <body>
        <main class="card">
          <div class="brand">$brandWordmark</div>
          <div class="icon-wrap">
            <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round">
              <polyline points="20 6 9 17 4 12"/>
            </svg>
          </div>
          <h1>$heading</h1>
          <p>$bodyText</p>
          <div class="divider"></div>
          <div class="hint">$closeHint</div>
        </main>
        </body>
        </html>
    """.trimIndent()
    }

    private fun errorPage(message: String): String {
        val brandConfig = cloudflareConfigRepository.currentConfig()
        val appName = brandConfig.resolvedAppName()
        val appNameHtml = appName.escapeHtml()
        val brandWordmark = brandWordmarkHtml(appName)
        val theme = brandConfig.theme.sanitized()
        val bgHex = theme.backgroundHex
        val surfaceHex = theme.surfaceHex
        val primaryHex = theme.primaryHex

        val isAr = isArabicLocale()
        val htmlLang = if (isAr) "ar" else "en"
        val htmlDir = if (isAr) "rtl" else "ltr"
        val pageTitle = if (isAr) "$appNameHtml — تنبيه" else "$appNameHtml — Pairing Notice"
        val heading = if (isAr) "تعذر إكمال الإقران" else "Unable to complete pairing"
        val retryBtn = if (isAr) "الرجوع والمحاولة مجدداً" else "Go Back & Try Again"
        return """
        <!doctype html>
        <html lang="$htmlLang" dir="$htmlDir">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
          <meta name="theme-color" content="$bgHex">
          <title>$pageTitle</title>
          <style>
            * { box-sizing: border-box; margin: 0; padding: 0; }
            body {
              font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "SF Pro Display", "Cairo", Roboto, sans-serif;
              background:
                radial-gradient(ellipse 75% 45% at 50% -10%, rgba(248, 113, 113, 0.14), transparent 65%),
                $bgHex;
              color: #F4F7FB;
              min-height: 100dvh;
              display: flex;
              align-items: center;
              justify-content: center;
              padding: 24px 18px;
            }
            .card {
              max-width: 400px;
              width: 100%;
              background: $surfaceHex;
              border: 1px solid rgba(248, 113, 113, 0.28);
              border-radius: 22px;
              padding: 36px 26px 28px;
              text-align: center;
              box-shadow: 0 24px 60px rgba(0, 0, 0, 0.55);
            }
            .brand {
              font-size: 16px;
              font-weight: 800;
              color: #9AA7BC;
              margin-bottom: 24px;
            }
            .brand span { color: $primaryHex; }
            .icon-wrap {
              width: 64px;
              height: 64px;
              margin: 0 auto 18px;
              border-radius: 50%;
              background: rgba(248, 113, 113, 0.12);
              border: 1.5px solid rgba(248, 113, 113, 0.35);
              color: #F87171;
              display: grid;
              place-items: center;
            }
            h1 {
              font-size: 20px;
              font-weight: 750;
              color: #F4F7FB;
              margin-bottom: 10px;
            }
            p {
              color: #9AA7BC;
              line-height: 1.6;
              font-size: 13.5px;
            }
            button {
              margin-top: 24px;
              width: 100%;
              height: 46px;
              border: 1px solid rgba(255, 255, 255, 0.12);
              border-radius: 999px;
              background: #192234;
              color: #F4F7FB;
              font-weight: 700;
              font-size: 14px;
              cursor: pointer;
              transition: background 0.15s ease;
            }
            button:hover { background: #222F47; }
          </style>
        </head>
        <body>
        <main class="card">
          <div class="brand">$brandWordmark</div>
          <div class="icon-wrap">
            <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
              <circle cx="12" cy="12" r="10"/><line x1="12" y1="8" x2="12" y2="12"/><line x1="12" y1="16" x2="12.01" y2="16"/>
            </svg>
          </div>
          <h1>$heading</h1>
          <p>${message.escapeHtml()}</p>
          <button type="button" onclick="window.history.back()">$retryBtn</button>
        </main>
        </body>
        </html>
    """.trimIndent()
    }

    private fun String.escapeHtml(): String =
        replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}

data class ProviderQrPairingState(
    val status: ProviderQrPairingStatus = ProviderQrPairingStatus.IDLE,
    val url: String? = null,
    val qrBitmap: Bitmap? = null,
    val expiresAtMs: Long = 0L,
    val message: String? = null,
    val username: String? = null,
    val password: String? = null
)

enum class ProviderQrPairingStatus {
    IDLE, READY, RECEIVING, COMPLETE, ERROR
}
