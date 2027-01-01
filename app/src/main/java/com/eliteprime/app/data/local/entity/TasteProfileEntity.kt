package com.eliteprime.app.data.local.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id
import io.objectbox.annotation.Index

/**
 * Local taste onboarding profile stored in ObjectBox, scoped per household [profileId].
 * Legacy row `id = 1L` automatically maps to the default `"main"` profile.
 */
@Entity
data class TasteProfileEntity(
    @Id(assignable = true) var id: Long = 1L,
    @Index var profileId: String = "profile_main",
    var onboardingCompleted: Boolean = false,
    var onboardingSkipped: Boolean = false,
    var selectedGenresCsv: String = "",
    var selectedBrandsCsv: String = "",
    var selectedSeedTitlesJson: String = "[]",
    var prewarmCompletedAtMs: Long = 0L,
    var updatedAtMs: Long = 0L
)
