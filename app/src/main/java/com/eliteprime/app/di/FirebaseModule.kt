package com.eliteprime.app.di

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Qualifier for the secondary FirebaseApp (`elitprime-a6b59`) that hosts legacy
 * `trending_media` documents while the primary `[DEFAULT]` FirebaseApp
 * (`meem-tv-control`) handles Control Panel config, User Sync, Sports Radar
 * (`sports_radar/{date}`), Auth, Remote Config, Crashlytics, and Performance.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LegacyMediaApp

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LegacyMediaFirestore

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class LegacyMediaAuth

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {

    private const val LEGACY_MEDIA_APP_NAME = "legacy_media"
    private const val LEGACY_PROJECT_ID = "elitprime-a6b59"
    private const val LEGACY_APP_ID = "1:652504288822:android:18cc0238aaa31164cbd297"
    private const val LEGACY_API_KEY = "AIzaSyCG2D4_rGhyAcDyXisjzM9hMuX5vJS8_EQ"
    private const val LEGACY_GCM_SENDER_ID = "652504288822"
    private const val LEGACY_STORAGE_BUCKET = "elitprime-a6b59.firebasestorage.app"

    @Provides
    @Singleton
    @LegacyMediaApp
    fun provideLegacyMediaFirebaseApp(
        @ApplicationContext context: Context
    ): FirebaseApp {
        FirebaseApp.getApps(context).firstOrNull { it.name == LEGACY_MEDIA_APP_NAME }?.let {
            return it
        }
        val options = FirebaseOptions.Builder()
            .setProjectId(LEGACY_PROJECT_ID)
            .setApplicationId(LEGACY_APP_ID)
            .setApiKey(LEGACY_API_KEY)
            .setGcmSenderId(LEGACY_GCM_SENDER_ID)
            .setStorageBucket(LEGACY_STORAGE_BUCKET)
            .build()
        return try {
            FirebaseApp.initializeApp(context, options, LEGACY_MEDIA_APP_NAME)
        } catch (_: IllegalStateException) {
            FirebaseApp.getInstance(LEGACY_MEDIA_APP_NAME)
        }
    }

    @Provides
    @Singleton
    @LegacyMediaFirestore
    fun provideLegacyMediaFirestore(
        @LegacyMediaApp legacyApp: FirebaseApp
    ): FirebaseFirestore {
        val firestore = FirebaseFirestore.getInstance(legacyApp)
        val settings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(
                PersistentCacheSettings.newBuilder()
                    .setSizeBytes(40L * 1024L * 1024L) // 40MB local offline cache
                    .build()
            )
            .build()
        try {
            firestore.firestoreSettings = settings
        } catch (_: IllegalStateException) {
            // Firestore settings already configured for this process
        }
        return firestore
    }

    @Provides
    @Singleton
    @LegacyMediaAuth
    fun provideLegacyMediaAuth(
        @LegacyMediaApp legacyApp: FirebaseApp
    ): FirebaseAuth {
        return FirebaseAuth.getInstance(legacyApp)
    }

    private const val USER_SYNC_APP_NAME = "user_sync_control"
    private const val USER_SYNC_PROJECT_ID = "meem-tv-control"
    private const val USER_SYNC_APP_ID = "1:409339608246:android:aea5a96c30390afc47fa17"
    private const val USER_SYNC_API_KEY = "AIzaSyBEIyi4tX3Hr4aChyaISqTG_FSXn2KaGr4"
    private const val USER_SYNC_GCM_SENDER_ID = "409339608246"
    private const val USER_SYNC_STORAGE_BUCKET = "meem-tv-control.firebasestorage.app"

    private fun resolveUserSyncFirebaseApp(context: Context): FirebaseApp {
        val defaultApp = runCatching { FirebaseApp.getInstance() }.getOrNull()
        if (defaultApp != null && defaultApp.options.projectId == USER_SYNC_PROJECT_ID) {
            return defaultApp
        }
        FirebaseApp.getApps(context).firstOrNull { it.name == USER_SYNC_APP_NAME }?.let {
            return it
        }
        val options = FirebaseOptions.Builder()
            .setProjectId(USER_SYNC_PROJECT_ID)
            .setApplicationId(USER_SYNC_APP_ID)
            .setApiKey(USER_SYNC_API_KEY)
            .setGcmSenderId(USER_SYNC_GCM_SENDER_ID)
            .setStorageBucket(USER_SYNC_STORAGE_BUCKET)
            .build()
        return try {
            FirebaseApp.initializeApp(context, options, USER_SYNC_APP_NAME)
        } catch (_: IllegalStateException) {
            FirebaseApp.getInstance(USER_SYNC_APP_NAME)
        }
    }

    @Provides
    @Singleton
    fun provideFirebaseFirestore(
        @ApplicationContext context: Context
    ): FirebaseFirestore {
        return FirebaseFirestore.getInstance(resolveUserSyncFirebaseApp(context))
    }

    @Provides
    @Singleton
    fun provideFirebaseAuth(
        @ApplicationContext context: Context
    ): FirebaseAuth {
        return FirebaseAuth.getInstance(resolveUserSyncFirebaseApp(context))
    }
}
