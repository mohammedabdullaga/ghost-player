import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.objectbox)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.firebase.perf)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val theSportsDbApiKey: String = (localProps.getProperty("THESPORTSDB_API_KEY") ?: "").trim()
val meemConfigBaseUrl: String = (
    localProps.getProperty("MEEM_CONFIG_BASE_URL")
        ?: System.getenv("MEEM_CONFIG_BASE_URL")
        ?: "https://meem-control-panel.workers.dev"
    ).trim().trimEnd('/')
val qrPairingBaseUrl: String = (
    localProps.getProperty("QR_PAIRING_BASE_URL")
        ?: System.getenv("QR_PAIRING_BASE_URL")
        ?: "https://tv-quick-login.pages.dev"
    ).trim().trimEnd('/')

val releaseStoreFileProp: String = (
    localProps.getProperty("MEEM_RELEASE_STORE_FILE")
        ?: System.getenv("MEEM_RELEASE_STORE_FILE")
        ?: ""
    ).trim()
val releaseStorePasswordProp: String = (
    localProps.getProperty("MEEM_RELEASE_STORE_PASSWORD")
        ?: System.getenv("MEEM_RELEASE_STORE_PASSWORD")
        ?: ""
    ).trim()
val releaseKeyAliasProp: String = (
    localProps.getProperty("MEEM_RELEASE_KEY_ALIAS")
        ?: System.getenv("MEEM_RELEASE_KEY_ALIAS")
        ?: ""
    ).trim()
val releaseKeyPasswordProp: String = (
    localProps.getProperty("MEEM_RELEASE_KEY_PASSWORD")
        ?: System.getenv("MEEM_RELEASE_KEY_PASSWORD")
        ?: ""
    ).trim()
val resolvedReleaseKeystoreFile = releaseStoreFileProp.takeIf { it.isNotEmpty() }?.let { rootProject.file(it) }
val hasReleaseSigning = resolvedReleaseKeystoreFile != null &&
    resolvedReleaseKeystoreFile.exists() &&
    releaseStorePasswordProp.isNotEmpty() &&
    releaseKeyAliasProp.isNotEmpty() &&
    releaseKeyPasswordProp.isNotEmpty()

// Arena Live release signing — read from local.properties or environment variables (never hardcoded).
// Keystore extracted from old Arena project into gitignored `keystore/arena-release.jks`.
val arenaReleaseStoreFileProp: String = (
    localProps.getProperty("ARENA_RELEASE_STORE_FILE")
        ?: System.getenv("ARENA_RELEASE_STORE_FILE")
        ?: "keystore/arena-release.jks"
    ).trim()
val arenaReleaseStorePasswordProp: String = (
    localProps.getProperty("ARENA_RELEASE_STORE_PASSWORD")
        ?: System.getenv("ARENA_RELEASE_STORE_PASSWORD")
        ?: ""
    ).trim()
val arenaReleaseKeyAliasProp: String = (
    localProps.getProperty("ARENA_RELEASE_KEY_ALIAS")
        ?: System.getenv("ARENA_RELEASE_KEY_ALIAS")
        ?: ""
    ).trim()
val arenaReleaseKeyPasswordProp: String = (
    localProps.getProperty("ARENA_RELEASE_KEY_PASSWORD")
        ?: System.getenv("ARENA_RELEASE_KEY_PASSWORD")
        ?: ""
    ).trim()
val resolvedArenaReleaseKeystoreFile = arenaReleaseStoreFileProp.takeIf { it.isNotEmpty() }?.let { rootProject.file(it) }
val hasArenaReleaseSigning = resolvedArenaReleaseKeystoreFile != null &&
    resolvedArenaReleaseKeystoreFile.exists() &&
    arenaReleaseStorePasswordProp.isNotEmpty() &&
    arenaReleaseKeyAliasProp.isNotEmpty() &&
    arenaReleaseKeyPasswordProp.isNotEmpty()

android {
    namespace = "com.eliteprime.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "meem.tv"
        minSdk = 25
        targetSdk = 37
        versionCode = 35
        versionName = "3.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "THESPORTSDB_API_KEY", "\"$theSportsDbApiKey\"")
        buildConfigField("String", "CONFIG_BASE_URL", "\"$meemConfigBaseUrl\"")
        buildConfigField("String", "QR_PAIRING_BASE_URL", "\"$qrPairingBaseUrl\"")

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = resolvedReleaseKeystoreFile
                storePassword = releaseStorePasswordProp
                keyAlias = releaseKeyAliasProp
                keyPassword = releaseKeyPasswordProp
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
        create("arenaRelease") {
            if (hasArenaReleaseSigning) {
                storeFile = resolvedArenaReleaseKeystoreFile
                storePassword = arenaReleaseStorePasswordProp
                keyAlias = arenaReleaseKeyAliasProp
                keyPassword = arenaReleaseKeyPasswordProp
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    flavorDimensions += "brand"
    productFlavors {
        create("meem") {
            dimension = "brand"
            // Kept as "meem.tv" to match app/google-services.json & existing release installs.
            applicationId = "meem.tv"
            buildConfigField("String", "BRAND_ID", "\"meem_tv\"")
            buildConfigField("String", "CONFIG_BASE_URL", "\"$meemConfigBaseUrl\"")
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        create("arena") {
            dimension = "brand"
            // Matches legacy ArenaLive installs so existing users receive an in-place update.
            applicationId = "com.eliteprime.app"
            buildConfigField("String", "BRAND_ID", "\"arena_live\"")
            buildConfigField(
                "String",
                "CONFIG_BASE_URL",
                "\"https://meem-control-panel.hamodchk.workers.dev\""
            )
            resValue("string", "app_name", "ArenaLive")
            signingConfig = if (hasArenaReleaseSigning) {
                signingConfigs.getByName("arenaRelease")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    buildTypes {
        debug {
            // Ensure debug variants always use the debug keystore rather than flavor release signing.
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Release signingConfig is inherited from each productFlavor (meem -> release, arena -> arenaRelease).
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xannotation-default-target=param-property")
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    // Firebase (Crashlytics + Trending Firestore only; Remote Config removed)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.perf)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)

    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)

    // Compose
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    // Compose TV
    implementation(libs.compose.tv.foundation)
    implementation(libs.compose.tv.material)
    implementation(libs.engage.tv)
    implementation(libs.androidx.documentfile)

    // REMOVED: ObjectBox manual dependencies. The plugin handles this for you!

    // Media3
    implementation(files("libs/media3-decoder-ffmpeg-1.11.0.aar"))
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.rtsp)
    implementation(libs.media3.exoplayer.smoothstreaming)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.work.compiler)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)

    // Image Loading
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // Lifecycle & Navigation
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)

    // libVLC
    implementation("org.videolan.android:libvlc-all:3.5.1")

    // WorkManager
    implementation(libs.work.runtime.ktx)

    // QR Code
    implementation(libs.zxing.core)

    // ML Kit Text Recognition (Bundled on-device Latin model for match clock Auto Sync)
    implementation(libs.mlkit.text.recognition)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}