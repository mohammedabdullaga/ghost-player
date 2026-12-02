package com.eliteprime.app.data.model

data class TrendingMediaItem(
    val mediaId: String,
    val tmdbId: Int,
    val type: String, // "movie" or "tv"
    val title: String,
    val posterPath: String,
    val viewsCount: Long,
    val lastWatchedAtMs: Long,
    val uniqueViewersCount: Int = 0
) {
    val isMovie: Boolean get() = type == "movie"
    val isSeries: Boolean get() = type == "tv"

    fun resolvedPosterUrl(fallbackLocalPoster: String? = null): String {
        val raw = posterPath.trim()
        return when {
            raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
            raw.startsWith("/") -> "https://image.tmdb.org/t/p/w342$raw"
            !fallbackLocalPoster.isNullOrBlank() -> fallbackLocalPoster
            else -> ""
        }
    }
}

data class ResolvedTrendingMedia(
    val item: TrendingMediaItem,
    val localMovieId: Long? = null,
    val localSeriesId: Long? = null,
    val localTitle: String? = null,
    val localPosterUrl: String? = null
) {
    val isPlayableInCatalog: Boolean
        get() = localMovieId != null || localSeriesId != null

    val displayPosterUrl: String
        get() = item.resolvedPosterUrl(localPosterUrl)
}

/**
 * Pairs a resolved local catalog entity (Movie or Series) with its weekly trending counts
 * so Home, Movies, and Series rows can display the fire view counter badge.
 */
data class LocalTrendingMedia<T>(
    val media: T,
    val viewsCount: Long,
    val uniqueViewersCount: Int = 0
)
