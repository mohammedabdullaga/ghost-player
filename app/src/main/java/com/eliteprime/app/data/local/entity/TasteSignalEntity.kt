package com.eliteprime.app.data.local.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id
import io.objectbox.annotation.Index

/**
 * Local implicit/explicit user taste signal stored in ObjectBox, scoped per household [profileId].
 *
 * Supported [signalType] values:
 * - "onboarding_seed": explicit title chosen during onboarding
 * - "watch_3m": implicit watch duration > 3 minutes (180,000 ms)
 * - "completed": implicit completion (>= 85% watched)
 * - "favorite": explicit favorite action
 * - "skip": explicit dismiss / skip negative signal
 */
@Entity
data class TasteSignalEntity(
    @Id var id: Long = 0,
    @Index var profileId: String = "profile_main",
    @Index var contentKey: String = "",
    var contentType: String = "", // "movie" | "series"
    var title: String = "",
    var categoryName: String = "",
    var genresCsv: String = "",
    var brandKey: String = "",
    var tmdbId: Int = 0,
    var originalLanguage: String = "",
    @Index var signalType: String = "",
    var weight: Double = 0.0,
    var watchDurationMs: Long = 0L,
    var createdAtMs: Long = System.currentTimeMillis()
)
