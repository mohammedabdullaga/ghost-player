package com.eliteprime.app.di

import com.eliteprime.app.data.remote.EspnScoreboardApiService
import com.eliteprime.app.data.remote.SportsApiService
import com.eliteprime.app.data.remote.TheIntroDbApiService
import com.eliteprime.app.data.remote.TheSportsDbApiService
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.XtreamApi
import com.eliteprime.app.data.remote.util.RateLimitInterceptor
import com.eliteprime.app.domain.model.ProxyConfig
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.TypeAdapter
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import kotlinx.serialization.json.Json
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.URI
import java.net.SocketAddress
import java.io.IOException
import java.io.File
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import javax.inject.Singleton
import android.content.Context
import com.eliteprime.app.util.VpnSecurityGuard
import dagger.hilt.android.qualifiers.ApplicationContext

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideGson(): Gson {
        return GsonBuilder()
            .registerTypeAdapter(Double::class.java, object : TypeAdapter<Double>() {
                override fun write(out: JsonWriter, value: Double?) { out.value(value) }
                override fun read(`in`: JsonReader): Double? {
                    if (`in`.peek() == JsonToken.NULL) { `in`.nextNull(); return 0.0 }
                    val s = `in`.nextString()
                    return if (s.isEmpty()) 0.0 else s.toDoubleOrNull() ?: 0.0
                }
            }.nullSafe())
            .registerTypeAdapter(Int::class.java, object : TypeAdapter<Int>() {
                override fun write(out: JsonWriter, value: Int?) { out.value(value) }
                override fun read(`in`: JsonReader): Int? {
                    if (`in`.peek() == JsonToken.NULL) { `in`.nextNull(); return 0 }
                    val s = `in`.nextString()
                    return if (s.isEmpty()) 0 else s.toIntOrNull() ?: 0
                }
            }.nullSafe())
            .registerTypeAdapter(Long::class.java, object : TypeAdapter<Long>() {
                override fun write(out: JsonWriter, value: Long?) { out.value(value) }
                override fun read(`in`: JsonReader): Long? {
                    if (`in`.peek() == JsonToken.NULL) { `in`.nextNull(); return 0L }
                    val s = `in`.nextString()
                    return if (s.isEmpty()) 0L else s.toLongOrNull() ?: 0L
                }
            }.nullSafe())
            .create()
    }

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideProxySelector(): ProxySelector {
        return object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                if (!ProxyConfig.isEnabled) return listOf(Proxy.NO_PROXY)

                val host = uri?.host ?: ""
                // Bypass local engine, metadata providers, and remote config endpoint
                if (host == "127.0.0.1" || 
                    host == "localhost" || 
                    host.contains("tmdb.org", ignoreCase = true) || 
                    host.contains("themoviedb.org", ignoreCase = true) ||
                    host.contains("theintrodb.org", ignoreCase = true) ||
                    host.contains("thesportsdb.com", ignoreCase = true) ||
                    host.contains("espn.com", ignoreCase = true) ||
                    host.contains("espncdn.com", ignoreCase = true) ||
                    host.contains("api.arenaliveapp.top", ignoreCase = true) ||
                    host.contains("dropremax.site", ignoreCase = true)) {
                    return listOf(Proxy.NO_PROXY)
                }

                if (ProxyConfig.isEnabled) {
                    // Routing through local Secure Streaming SOCKS5 daemon
                    return listOf(Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", 1080)))
                } else {
                    return listOf(Proxy.NO_PROXY)
                }
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        @ApplicationContext context: Context,
        proxySelector: ProxySelector
    ): OkHttpClient {
        val trustAllManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustAllManager), SecureRandom())
        }

        return OkHttpClient.Builder()
            .cache(
                Cache(
                    directory = File(context.cacheDir, "http_cache"),
                    maxSize = 16L * 1024 * 1024 // Reduced to 16 MB as requested
                )
            )
            .sslSocketFactory(sslContext.socketFactory, trustAllManager)
            .hostnameVerifier(HostnameVerifier { _, _ -> true })
            .proxySelector(proxySelector)
            .connectTimeout(NetworkTimeoutConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NetworkTimeoutConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NetworkTimeoutConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectionPool(ConnectionPool(64, 10, TimeUnit.MINUTES))
            .dispatcher(Dispatcher().apply {
                maxRequests = 128
                maxRequestsPerHost = 32
            })
            .addInterceptor { chain ->
                val request = chain.request()
                if (VpnSecurityGuard.isSecurityViolated(context)) {
                    android.util.Log.e("SecurityInterceptor", "SECURITY POLICY VIOLATION: Active VPN or Packet Sniffing application detected! Blocking request to ${request.url}")
                    throw IOException("Security Policy Violation: Active VPN or Packet Sniffing application detected.")
                }
                val builder = request.newBuilder()
                if (request.header("User-Agent").isNullOrBlank()) {
                    builder.header("User-Agent", "ElitPrime")
                }
                chain.proceed(builder.build())
            }
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            })
            .addInterceptor(RateLimitInterceptor(60))
            .build()
    }

    @Provides
    @Singleton
    fun provideTmdbApi(client: OkHttpClient, gson: Gson): TmdbApiService {
        return Retrofit.Builder()
            .baseUrl("https://api.themoviedb.org/3/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(TmdbApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideXtreamApi(client: OkHttpClient, gson: Gson): XtreamApi {
        return Retrofit.Builder()
            .baseUrl("http://localhost/") // Placeholder, using @Url
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(XtreamApi::class.java)
    }

    @Provides
    @Singleton
    fun provideSportsApiService(client: OkHttpClient, gson: Gson): SportsApiService {
        return Retrofit.Builder()
            .baseUrl("https://cms.ghosttvs.com/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(SportsApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideTheIntroDbApiService(client: OkHttpClient): TheIntroDbApiService {
        // Use a clean default Gson instance so nullable Long?/Int? fields (start_ms, end_ms)
        // preserve JSON nulls instead of being coerced to 0L by the custom Xtream adapters.
        return Retrofit.Builder()
            .baseUrl("https://api.theintrodb.org/v4/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TheIntroDbApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideTheSportsDbApiService(client: OkHttpClient): TheSportsDbApiService {
        return Retrofit.Builder()
            .baseUrl("https://www.thesportsdb.com/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TheSportsDbApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideEspnScoreboardApiService(client: OkHttpClient): EspnScoreboardApiService {
        return Retrofit.Builder()
            .baseUrl("https://site.api.espn.com/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(EspnScoreboardApiService::class.java)
    }
}

object NetworkTimeoutConfig {
    const val CONNECT_TIMEOUT_SECONDS = 60L
    const val READ_TIMEOUT_SECONDS = 600L // Increased to 10 minutes for massive lists
    const val WRITE_TIMEOUT_SECONDS = 60L
}
