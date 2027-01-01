# =========================================================================
# MeeM TV — Hardened & Release-Safe R8 / ProGuard Configuration
# =========================================================================
# Design goals:
#  1. Strong obfuscation of ALL proprietary business logic (players, audio
#     injection, OCR sync engine, repositories, config clients, proxy logic,
#     ViewModels, Compose screens) flattened into a single package `o.*`.
#  2. Zero release crashes: exact, minimal bypasses for JNI native bindings,
#     ObjectBox entities/cursors, Gson/Retrofit DTOs, kotlinx.serialization,
#     persisted enums, Media3 FFmpeg AAR, libVLC, ML Kit, and Compose layers.
#  3. Debug/verbose/info logs stripped from release bytecode while preserving
#     Log.w/Log.e and Crashlytics line-number demangling via mapping.txt.
# =========================================================================

# -------------------------------------------------------------------------
# 0. R8 Optimization, Class Flattening & Log Stripping
# -------------------------------------------------------------------------
# Flatten all obfuscated classes into a single package to hide app architecture
-repackageclasses 'o'
-allowaccessmodification

# Scrub original Kotlin/Java source file names while preserving Crashlytics
# line-number demangling (demangled automatically using uploaded mapping.txt)
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, Exceptions, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Strip verbose, debug, and info logs (stream URLs, tokens, hosts) in release
# while keeping Log.w / Log.e and Firebase Crashlytics reporting intact
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Keep runtime annotations needed by Retrofit, Gson, Hilt, kotlinx.serialization
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# Suppress harmless missing-class warnings from optional transitive libraries
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn com.google.gson.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**
-dontwarn org.videolan.libvlc.**
-dontwarn io.objectbox.**

# -------------------------------------------------------------------------
# 1. Android Components & WorkManager / Hilt Workers (Manifest & Reflection)
# -------------------------------------------------------------------------
-keep public class * extends android.app.Application
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep @androidx.hilt.work.HiltWorker class * { *; }

# Explicit @Keep annotation bypass
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# -------------------------------------------------------------------------
# 2. Native JNI Bindings (ByeDPI C Core — libsecurestreaming.so)
# -------------------------------------------------------------------------
# Keep all native method names & descriptors so JNI symbol lookup never breaks
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# native-lib.c exports Java_com_eliteprime_app_data_remote_proxy_SecureStreamingManager_jni*
# Keep ONLY the class name & native methods — Kotlin startup args & helpers stay obfuscated!
-keep class com.eliteprime.app.data.remote.proxy.SecureStreamingManager {
    native <methods>;
}

# -------------------------------------------------------------------------
# 3. ObjectBox Database, Entities, Generated Cursors & Converters
# -------------------------------------------------------------------------
-keep class io.objectbox.** { *; }
-keep interface io.objectbox.** { *; }
-keep @io.objectbox.annotation.Entity class * { *; }
-keep class * implements io.objectbox.converter.PropertyConverter { *; }

# Keep entity classes, generated *_ / *Cursor classes, and MyObjectBox
# (LiveStream, Movie, Series, Episode are also deserialized via Gson)
-keep class com.eliteprime.app.data.local.entity.** { *; }
-keepclassmembers class com.eliteprime.app.data.local.entity.** { *; }

# -------------------------------------------------------------------------
# 4. Media Engines (libVLC JNI + Local Media3 FFmpeg Decoder AAR)
# -------------------------------------------------------------------------
# libVLC C++ core invokes Java callbacks via JNI FindClass/GetMethodID
-keep class org.videolan.libvlc.** { *; }
-keep interface org.videolan.libvlc.** { *; }
-keepclassmembers class org.videolan.libvlc.** { *; }

# Local libs/media3-decoder-ffmpeg-1.11.0.aar is loaded via Class.forName
# by DefaultRenderersFactory and calls native JNI methods in libffmpegJNI.so
-keep class androidx.media3.decoder.ffmpeg.** { *; }
-keepclassmembers class androidx.media3.decoder.ffmpeg.** { *; }

# Media3 reflection-loaded extractors & decoders (safe guard alongside Media3 consumer rules)
-keep class androidx.media3.exoplayer.hls.HlsMediaSource$Factory { public <init>(...); }
-keep class androidx.media3.exoplayer.dash.DashMediaSource$Factory { public <init>(...); }
-keep class androidx.media3.exoplayer.smoothstreaming.SsMediaSource$Factory { public <init>(...); }
-keep class androidx.media3.exoplayer.rtsp.RtspMediaSource$Factory { public <init>(...); }

# NOTE: com.eliteprime.app.player.** (ExoPlayerEngine, VlcPlayerEngine,
# LiveAudioInjectorManager, MatchClockAutoSyncEngine, CommentaryDelayAudioProcessor)
# is intentionally NOT kept so all proprietary player & sync logic is obfuscated!

# -------------------------------------------------------------------------
# 5. Gson & Retrofit Serialization (Exact DTO Bypasses Only)
# -------------------------------------------------------------------------
# Gson TypeToken generic signatures & custom TypeAdapters
-keep,allowobfuscation,allowshrinking class com.google.gson.reflect.TypeToken
-keep,allowobfuscation,allowshrinking class * extends com.google.gson.reflect.TypeToken
-keep class com.eliteprime.app.data.remote.util.FlexibleStringAdapter {
    public <init>();
}
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepclassmembers class * {
    @com.google.gson.annotations.JsonAdapter <fields>;
}

# Retrofit API interfaces (keep annotations & generic return types; allow impl obfuscation)
-keep,allowobfuscation,allowshrinking interface com.eliteprime.app.data.remote.XtreamApi { *; }
-keep,allowobfuscation,allowshrinking interface com.eliteprime.app.data.remote.TmdbApiService { *; }
-keep,allowobfuscation,allowshrinking interface com.eliteprime.app.data.remote.TheSportsDbApiService { *; }
-keep,allowobfuscation,allowshrinking interface com.eliteprime.app.data.remote.EspnScoreboardApiService { *; }
-keep,allowobfuscation,allowshrinking interface com.eliteprime.app.data.remote.TheIntroDbApiService { *; }
-keepclassmembers,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Exact Gson DTOs (many fields rely on Kotlin property names without @SerializedName)
# NOTE: XtreamStreamParser, XtreamUrlFactory, NetworkManager, RateLimitInterceptor,
# and all repositories remain FULLY OBFUSCATED!
-keep class com.eliteprime.app.data.remote.XtreamMovieInfoResponse { *; }
-keep class com.eliteprime.app.data.remote.XtreamMovieInfo { *; }
-keep class com.eliteprime.app.data.remote.XtreamSeriesInfoResponse { *; }
-keep class com.eliteprime.app.data.remote.XtreamSeriesMetadata { *; }
-keep class com.eliteprime.app.data.remote.XtreamEpisodeDto { *; }
-keep class com.eliteprime.app.data.remote.XtreamEpisodeMetadata { *; }
-keep class com.eliteprime.app.data.remote.XtreamSeasonResponse { *; }
-keep class com.eliteprime.app.data.remote.XtreamEpgResponse { *; }
-keep class com.eliteprime.app.data.remote.XtreamEpgListing { *; }
-keep class com.eliteprime.app.data.remote.XtreamAuthResponse { *; }
-keep class com.eliteprime.app.data.remote.XtreamUserInfo { *; }
-keep class com.eliteprime.app.data.remote.XtreamServerInfo { *; }
-keep class com.eliteprime.app.data.remote.XtreamCategoryResponse { *; }

-keep class com.eliteprime.app.data.remote.TmdbGenreResponse { *; }
-keep class com.eliteprime.app.data.remote.TmdbGenre { *; }
-keep class com.eliteprime.app.data.remote.TmdbSearchResponse { *; }
-keep class com.eliteprime.app.data.remote.TmdbTrendingResponse { *; }
-keep class com.eliteprime.app.data.remote.TmdbTrendingResult { *; }
-keep class com.eliteprime.app.data.remote.TmdbSearchResult { *; }
-keep class com.eliteprime.app.data.remote.TmdbImagesResponse { *; }
-keep class com.eliteprime.app.data.remote.TmdbImageLogo { *; }
-keep class com.eliteprime.app.data.remote.TmdbMediaDetailsResponse { *; }

-keep class com.eliteprime.app.data.remote.TheSportsDb* { *; }
-keep class com.eliteprime.app.data.remote.Espn* { *; }
-keep class com.eliteprime.app.data.remote.TheIntroDb* { *; }

# SportsRadar Gson disk-cache DTOs
-keep class com.eliteprime.app.data.model.RadarMatch { *; }
-keep class com.eliteprime.app.data.model.MatchTvBroadcaster { *; }
-keep class com.eliteprime.app.data.model.MatchGoalEvent { *; }
-keep class com.eliteprime.app.data.model.MatchedRadarChannel { *; }
-keep class com.eliteprime.app.data.model.CachedMatchedChannelGroup { *; }
-keep class com.eliteprime.app.data.model.ChannelMatchTier { *; }

# Taste Personalization Gson-persisted onboarding seed DTO
# (TasteScoringEngine scoring logic itself remains obfuscated)
-keep class com.eliteprime.app.data.personalization.TasteScoringEngine$OnboardingSeedTitle { *; }

# -------------------------------------------------------------------------
# 6. Kotlinx Serialization (@Serializable — BrandConfig, CloudSync, ControlPlane)
# -------------------------------------------------------------------------
# Official R8 full-mode-safe rules for kotlinx.serialization. Keeps only
# @Serializable classes, their Companion objects, and generated $$serializer classes.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclasseswithmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$$serializer { *; }
-keep @kotlinx.serialization.Serializable class ** {
    <fields>;
    <init>(...);
}
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}

# -------------------------------------------------------------------------
# 7. Persisted & Route-Serialized Enums (valueOf() Safety)
# -------------------------------------------------------------------------
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep enum com.eliteprime.app.domain.model.DownloadStatus { *; }
-keep enum com.eliteprime.app.domain.model.DownloadContentType { *; }
-keep enum com.eliteprime.app.domain.model.HomeShelfId { *; }
-keep enum com.eliteprime.app.domain.model.BrandButtonShape { *; }
-keep enum com.eliteprime.app.domain.model.DecoderMode { *; }
-keep enum com.eliteprime.app.domain.model.PlayerSurfaceMode { *; }
-keep enum com.eliteprime.app.domain.model.VodHttpProtocolMode { *; }
-keep enum com.eliteprime.app.domain.model.LiveStreamFormatMode { *; }
-keep enum com.eliteprime.app.domain.model.TimeshiftBackendPreference { *; }
-keep enum com.eliteprime.app.ui.screens.search.SearchResultFilter { *; }
-keep enum com.eliteprime.app.ui.screens.settings.SettingCategory { *; }

# -------------------------------------------------------------------------
# 8. Dependency Injection (Hilt / Dagger)
# -------------------------------------------------------------------------
# Hilt & Dagger ship complete consumer ProGuard rules. Keep only constructor
# injection annotations as a defensive guard; DI modules remain obfuscated.
-keepclassmembers class * {
    @javax.inject.Inject <init>(...);
    @jakarta.inject.Inject <init>(...);
    @dagger.assisted.AssistedInject <init>(...);
}

# -------------------------------------------------------------------------
# 9. Firebase, Google Engage TV & ML Kit (Bundled Latin OCR Model)
# -------------------------------------------------------------------------
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
-keep class com.google.mlkit.** { *; }
-keep interface com.google.mlkit.** { *; }
-keep class com.google.android.gms.vision.** { *; }
-keep class com.google.android.engage.** { *; }

# -------------------------------------------------------------------------
# 10. Jetpack Compose Graphics Layer & View Interop Stability Guard
# -------------------------------------------------------------------------
# Prevents R8 full-mode over-shrinking of Compose AndroidComposeView /
# RenderNodeLayer / ViewLayer / ViewInterop internals on mixed Android TV boxes.
-keep class androidx.compose.ui.node.OwnedLayer { *; }
-keep interface androidx.compose.ui.node.OwnedLayer { *; }
-keep class androidx.compose.ui.node.NodeCoordinator { *; }
-keep class androidx.compose.ui.node.LayoutNode { *; }
-keep class androidx.compose.ui.node.DrawModifierNode { *; }
-keep class androidx.compose.ui.node.DelegatableNode { *; }
-keep class androidx.compose.ui.platform.RenderNodeLayer { *; }
-keep class androidx.compose.ui.platform.ViewLayer { *; }
-keep class androidx.compose.ui.platform.AndroidComposeView { *; }
-keep class androidx.compose.ui.platform.AndroidComposeView$* { *; }
-keep class androidx.compose.ui.graphics.layer.** { *; }
-keep class androidx.compose.ui.viewinterop.** { *; }
-keep class androidx.compose.ui.platform.LayerMatrixCache { *; }
