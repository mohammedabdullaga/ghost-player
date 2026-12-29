package com.eliteprime.app.data.local.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id

/**
 * Singleton local taste onboarding profile stored in ObjectBox (id = 1L).
 * Keeps cold-start personalization 100% local with zero extra backend reads.
 */
@Entity
data class TasteProfileEntity(
    @Id(assignable = true) var id: Long = 1L,
    var onboardingCompleted: Boolean = false,
    var onboardingSkipped: Boolean = false,
    var selectedGenresCsv: String = "",
    var selectedBrandsCsv: String = "",
    var selectedSeedTitlesJson: String = "[]",
    var prewarmCompletedAtMs: Long = 0L,
    var updatedAtMs: Long = 0L
)
