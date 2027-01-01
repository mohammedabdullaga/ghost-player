package com.eliteprime.app.pairing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.Proxy
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "ProviderQrPairing"
private const val PAIRING_POLL_INTERVAL_MS = 1_500L
private const val PAIRING_RENEW_LEAD_MS = 10_000L
private const val PAIRING_HTTP_TIMEOUT_SEC = 10L
private const val QR_SIZE_PX = 384
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

/**
 * Cross-network QR login manager backed by the Cloudflare Worker pairing relay.
 *
 * Flow:
 * 1. TV requests a short-lived pairing session from Cloudflare (`POST /api/v1/qr-pairing/session`).
 * 2. TV renders the HTTPS pairing URL (`https://<worker>/pair?t=<token>`) as a QR code.
 * 3. User scans from any phone on any network (Wi-Fi or mobile data) and enters credentials.
 * 4. TV polls `GET /api/v1/qr-pairing/poll?t=<token>` with `X-Pairing-Secret`, atomically
 *    claiming & wiping credentials from D1, signs in via [XtreamRepository], and reports the
 *    outcome (`POST /api/v1/qr-pairing/result`) so the phone UI updates in real time.
 */
@Singleton
class ProviderQrPairingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val xtreamRepository: XtreamRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository,
    private val okHttpClient: dagger.Lazy<OkHttpClient>
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val directHttpClient: OkHttpClient by lazy {
        okHttpClient.get().newBuilder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(PAIRING_HTTP_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(PAIRING_HTTP_TIMEOUT_SEC, TimeUnit.SECONDS)
            .callTimeout(PAIRING_HTTP_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    private val _state = MutableStateFlow(ProviderQrPairingState())
    val state: StateFlow<ProviderQrPairingState> = _state.asStateFlow()

    private var pairingJob: Job? = null

    @Volatile
    private var activeSession: CloudPairingSession? = null

    fun startPairing() {
        stopPairingInternal(clearState = false)

        val baseUrl = resolveRelayBaseUrl()
        if (baseUrl == null) {
            _state.value = ProviderQrPairingState(
                status = ProviderQrPairingStatus.ERROR,
                message = "Cloud QR pairing server is not configured."
            )
            return
        }

        _state.value = ProviderQrPairingState(
            status = ProviderQrPairingStatus.IDLE,
            message = null
        )

        pairingJob = scope.launch {
            runPairingLoop(baseUrl)
        }
    }

    fun stopPairing(message: String? = null) {
        stopPairingInternal(clearState = true, message = message)
    }

    private fun stopPairingInternal(clearState: Boolean, message: String? = null) {
        pairingJob?.cancel()
        pairingJob = null

        val previousSession = activeSession
        activeSession = null

        val currentStatus = _state.value.status
        val baseUrl = resolveRelayBaseUrl()
        // Keep completed sessions intact so the phone browser's status poll sees the green checkmark.
        if (previousSession != null && baseUrl != null && currentStatus != ProviderQrPairingStatus.COMPLETE) {
            scope.launch {
                deleteSessionSafely(baseUrl, previousSession)
            }
        }

        if (clearState) {
            _state.value = ProviderQrPairingState(
                status = if (message == null) ProviderQrPairingStatus.IDLE else ProviderQrPairingStatus.ERROR,
                message = message
            )
        }
    }

    private suspend fun runPairingLoop(baseUrl: String) {
        var retryDelayMs = 4_000L

        while (scope.isActive) {
            val session = try {
                createSession(baseUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create Cloudflare QR pairing session", e)
                null
            }

            if (session == null) {
                _state.value = ProviderQrPairingState(
                    status = ProviderQrPairingStatus.ERROR,
                    message = if (isArabicLocale()) {
                        "تعذر الاتصال بخدمة رمز QR. جارٍ إعادة المحاولة…"
                    } else {
                        "Unable to reach QR login service. Retrying…"
                    }
                )
                delay(retryDelayMs)
                retryDelayMs = (retryDelayMs + 4_000L).coerceAtMost(15_000L)
                continue
            }

            retryDelayMs = 4_000L
            activeSession = session

            val qrBitmap = runCatching { generateQrBitmap(session.pairUrl) }.getOrNull()
            if (qrBitmap == null) {
                _state.value = ProviderQrPairingState(
                    status = ProviderQrPairingStatus.ERROR,
                    message = "Failed to generate QR code."
                )
                delay(4_000L)
                continue
            }

            _state.value = ProviderQrPairingState(
                status = ProviderQrPairingStatus.READY,
                pairingUrl = session.pairUrl,
                qrBitmap = qrBitmap,
                expiresAtMillis = session.expiresAtMs,
                message = "Scan from any phone — works on any network."
            )

            val completed = pollSessionUntilCompleteOrExpired(baseUrl, session, qrBitmap)
            if (completed) {
                return
            }

            // Session expired before completion: clean up and immediately issue a fresh QR session.
            if (activeSession?.token == session.token) {
                activeSession = null
            }
            deleteSessionSafely(baseUrl, session)
        }
    }

    /**
     * Polls [session] until login completes (returns true) or the session expires/needs renewal (returns false).
     */
    private suspend fun pollSessionUntilCompleteOrExpired(
        baseUrl: String,
        session: CloudPairingSession,
        qrBitmap: Bitmap
    ): Boolean {
        while (scope.isActive) {
            val remainingMs = session.expiresAtMs - System.currentTimeMillis()
            if (remainingMs <= PAIRING_RENEW_LEAD_MS && _state.value.status == ProviderQrPairingStatus.READY) {
                return false
            }

            delay(PAIRING_POLL_INTERVAL_MS)

            val pollResult = try {
                pollSession(baseUrl, session)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Transient QR poll error: ${e.message}")
                continue
            }

            when (pollResult.status) {
                "expired" -> return false
                "submitted" -> {
                    val username = pollResult.username.orEmpty().trim()
                    val password = pollResult.password.orEmpty()
                    if (username.isBlank() || password.isBlank()) {
                        continue
                    }

                    _state.value = _state.value.copy(
                        status = ProviderQrPairingStatus.RECEIVING,
                        message = if (isArabicLocale()) "جارٍ تسجيل الدخول…" else "Signing in…"
                    )

                    val loginSuccess = try {
                        xtreamRepository.login(username, password)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Xtream login failed during QR pairing", e)
                        false
                    }

                    if (loginSuccess) {
                        reportLoginResultSafely(baseUrl, session, success = true, errorMessage = null)
                        _state.value = _state.value.copy(
                            status = ProviderQrPairingStatus.COMPLETE,
                            username = username,
                            password = password,
                            message = "Account received. Starting sync..."
                        )
                        return true
                    } else {
                        val failMsg = if (isArabicLocale()) {
                            "فشل تسجيل الدخول. تأكد من اسم المستخدم وكلمة المرور."
                        } else {
                            "Login failed. Please check your username and password."
                        }
                        reportLoginResultSafely(baseUrl, session, success = false, errorMessage = failMsg)
                        _state.value = ProviderQrPairingState(
                            status = ProviderQrPairingStatus.READY,
                            pairingUrl = session.pairUrl,
                            qrBitmap = qrBitmap,
                            expiresAtMillis = session.expiresAtMs,
                            message = failMsg
                        )
                    }
                }
            }
        }
        return false
    }

    private suspend fun createSession(baseUrl: String): CloudPairingSession? = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("brandId", cloudflareConfigRepository.getAppBrandId())
            .put("lang", if (isArabicLocale()) "ar" else "en")
            .toString()

        val request = Request.Builder()
            .url("$baseUrl/api/v1/qr-pairing/session")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        directHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                Log.w(TAG, "createSession HTTP ${response.code}")
                return@use null
            }
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) return@use null
            val json = JSONObject(raw)
            val token = json.optString("token").trim()
            val pollSecret = json.optString("poll_secret").trim()
            val pairUrl = json.optString("pair_url").trim()
            val expiresAtMs = json.optLong("expires_at_ms", 0L)
            if (token.isBlank() || pollSecret.isBlank() || pairUrl.isBlank() || expiresAtMs <= 0L) {
                return@use null
            }
            CloudPairingSession(
                token = token,
                pollSecret = pollSecret,
                pairUrl = pairUrl,
                expiresAtMs = expiresAtMs
            )
        }
    }

    private suspend fun pollSession(
        baseUrl: String,
        session: CloudPairingSession
    ): CloudPollResponse = withContext(Dispatchers.IO) {
        val encodedToken = URLEncoder.encode(session.token, StandardCharsets.UTF_8.name())
        val request = Request.Builder()
            .url("$baseUrl/api/v1/qr-pairing/poll?t=$encodedToken")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("X-Pairing-Secret", session.pollSecret)
            .get()
            .build()

        directHttpClient.newCall(request).execute().use { response ->
            if (response.code == 404 || response.code == 410) {
                return@use CloudPollResponse(status = "expired")
            }
            if (!response.isSuccessful) {
                return@use CloudPollResponse(status = "pending")
            }
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) return@use CloudPollResponse(status = "pending")
            val json = JSONObject(raw)
            CloudPollResponse(
                status = json.optString("status", "pending"),
                username = json.optString("username").takeIf { it.isNotBlank() },
                password = json.optString("password").takeIf { it.isNotBlank() }
            )
        }
    }

    private suspend fun reportLoginResult(
        baseUrl: String,
        session: CloudPairingSession,
        success: Boolean,
        errorMessage: String?
    ) = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("token", session.token)
            .put("success", success)
            .apply {
                if (!errorMessage.isNullOrBlank()) {
                    put("errorMessage", errorMessage)
                }
            }
            .toString()

        val request = Request.Builder()
            .url("$baseUrl/api/v1/qr-pairing/result")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("X-Pairing-Secret", session.pollSecret)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        directHttpClient.newCall(request).execute().close()
    }

    private suspend fun deleteSession(
        baseUrl: String,
        session: CloudPairingSession
    ) = withContext(Dispatchers.IO) {
        val encodedToken = URLEncoder.encode(session.token, StandardCharsets.UTF_8.name())
        val request = Request.Builder()
            .url("$baseUrl/api/v1/qr-pairing/session?t=$encodedToken")
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("X-Pairing-Secret", session.pollSecret)
            .delete()
            .build()

        directHttpClient.newCall(request).execute().close()
    }

    private fun resolveRelayBaseUrl(): String? {
        val raw = BuildConfig.QR_PAIRING_BASE_URL
            .trim()
            .trimEnd('/')
        if (raw.isBlank()) return null
        if (!raw.startsWith("https://", ignoreCase = true) && !raw.startsWith("http://", ignoreCase = true)) {
            return null
        }
        return raw
    }

    private fun isArabicLocale(): Boolean {
        val lang = AppCompatDelegate.getApplicationLocales()[0]?.language
            ?: context.resources.configuration.locales[0]?.language
            ?: Locale.getDefault().language
        return lang.equals("ar", ignoreCase = true)
    }

    private suspend fun reportLoginResultSafely(
        baseUrl: String,
        session: CloudPairingSession,
        success: Boolean,
        errorMessage: String?
    ) {
        try {
            reportLoginResult(baseUrl, session, success, errorMessage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Failed to report QR login result: ${e.message}")
        }
    }

    private suspend fun deleteSessionSafely(
        baseUrl: String,
        session: CloudPairingSession
    ) {
        try {
            deleteSession(baseUrl, session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Failed to delete QR session: ${e.message}")
        }
    }

    private fun generateQrBitmap(content: String): Bitmap {
        val hints = mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to StandardCharsets.UTF_8.name()
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, QR_SIZE_PX, QR_SIZE_PX, hints)
        val pixels = IntArray(QR_SIZE_PX * QR_SIZE_PX)
        for (y in 0 until QR_SIZE_PX) {
            val offset = y * QR_SIZE_PX
            for (x in 0 until QR_SIZE_PX) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(QR_SIZE_PX, QR_SIZE_PX, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, QR_SIZE_PX, 0, 0, QR_SIZE_PX, QR_SIZE_PX)
        }
    }

    private data class CloudPairingSession(
        val token: String,
        val pollSecret: String,
        val pairUrl: String,
        val expiresAtMs: Long
    )

    private data class CloudPollResponse(
        val status: String,
        val username: String? = null,
        val password: String? = null
    )
}

data class ProviderQrPairingState(
    val status: ProviderQrPairingStatus = ProviderQrPairingStatus.IDLE,
    val pairingUrl: String? = null,
    val qrBitmap: Bitmap? = null,
    val expiresAtMillis: Long = 0L,
    val username: String? = null,
    val password: String? = null,
    val message: String? = null
)

enum class ProviderQrPairingStatus {
    IDLE,
    READY,
    RECEIVING,
    COMPLETE,
    ERROR
}
