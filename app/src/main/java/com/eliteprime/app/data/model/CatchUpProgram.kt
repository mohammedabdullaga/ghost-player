package com.eliteprime.app.data.model

data class CatchUpProgram(
    val id: String,
    val channelId: Long,
    val title: String,
    val description: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val hasArchive: Boolean,
    val isNowPlaying: Boolean,
    val rawServerStart: String? = null // e.g. "2026-11-19 13:00:00" from Xtream get_simple_data_table
) {
    val startEpochSec: Long get() = startTimeMs / 1000L
    val endEpochSec: Long get() = endTimeMs / 1000L
    val durationMinutes: Long get() = ((endTimeMs - startTimeMs) / 60_000L).coerceAtLeast(1L)
}
