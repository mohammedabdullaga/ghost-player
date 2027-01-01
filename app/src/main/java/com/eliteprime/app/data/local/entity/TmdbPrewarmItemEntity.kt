package com.eliteprime.app.data.local.entity

import io.objectbox.annotation.Entity
import io.objectbox.annotation.Id
import io.objectbox.annotation.Index

/**
 * Local ObjectBox cache of TMDB recommendation/discovery candidates:
 * - Onboarding pre-warm rows (`recommendations`, `similar`, `discover`) scoped by [profileId]
 * - Dynamic watch/favorite-triggered rows (`dynamic_recommendations`, `dynamic_similar`) scoped by [profileId]
 * - Shared details-screen "More Like This" rows (`detail_similar:*`)
 */
@Entity
data class TmdbPrewarmItemEntity(
    @Id var id: Long = 0,
    @Index var profileId: String = "profile_main",
    @Index var tmdbId: Int = 0,
    var mediaType: String = "movie", // "movie" | "tv"
    var sourceType: String = "discover", // "dynamic_recommendations" | "dynamic_similar" | "recommendations" | "similar" | "discover" | "detail_similar:*"
    @Index var seedContentKey: String = "",
    @Index var normalizedTitle: String = "",
    var title: String = "",
    var originalTitle: String = "",
    var originalLanguage: String = "",
    var posterPath: String = "",
    var backdropPath: String = "",
    var genreIdsCsv: String = "",
    var voteAverage: Double = 0.0,
    var voteCount: Int = 0,
    var relevanceScore: Double = 0.0,
    var cachedAtMs: Long = System.currentTimeMillis()
)
