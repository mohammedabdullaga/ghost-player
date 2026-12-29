package com.eliteprime.app.data.local.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id
import io.objectbox.annotation.Index

/**
 * Local ObjectBox cache of one-shot TMDB pre-warming results
 * (`recommendations`, `similar`, `discover`) generated after onboarding.
 * Enables cold-start personalization without extra backend or TMDB reads on Home launch.
 */
@Entity
data class TmdbPrewarmItemEntity(
    @Id var id: Long = 0,
    @Index var tmdbId: Int = 0,
    var mediaType: String = "movie", // "movie" | "tv"
    var sourceType: String = "discover", // "recommendations" | "similar" | "discover"
    @Index var normalizedTitle: String = "",
    var title: String = "",
    var originalTitle: String = "",
    var posterPath: String = "",
    var backdropPath: String = "",
    var genreIdsCsv: String = "",
    var voteAverage: Double = 0.0,
    var relevanceScore: Double = 0.0,
    var cachedAtMs: Long = System.currentTimeMillis()
)
