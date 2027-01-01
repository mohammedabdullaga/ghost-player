package com.eliteprime.app.ui.screens.dashboard

import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.LocalTrendingMedia
import com.eliteprime.app.data.model.MatchGoalEvent
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.domain.model.HomeShelfConfigManager
import com.eliteprime.app.domain.model.HomeShelfItemConfig

data class HomeCategoryRow(
    val categoryId: String,
    val categoryName: String,
    val type: String, // "movie" or "series"
    val items: List<Any> = emptyList() // List<Movie> or List<Series>
)

data class DashboardUiState(
    val isLoading: Boolean = true,
    val isTrendingLoading: Boolean = true,
    val liveCount: Int = 0,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val downloadsCount: Int = 0,
    val completedDownloadsCount: Int = 0,
    val latestDownloadPoster: String? = null,
    val providerHealth: DashboardProviderHealth = DashboardProviderHealth(),
    val homeShelves: List<HomeShelfItemConfig> = HomeShelfConfigManager.defaultShelves(),
    val hasCustomHomeShelves: Boolean = false,
    val continueWatching: List<PlaybackHistory> = emptyList(),
    val trendingMovies: List<TrendingItem<Movie>> = emptyList(),
    val trendingSeries: List<TrendingItem<Series>> = emptyList(),
    val topTeamMatches: List<RadarMatch> = emptyList(), // Top 5 European leagues' top 5 clubs matches (Today/Tomorrow, max 20)
    val selectedMatch: RadarMatch? = null,
    val isLoadingMatchChannels: Boolean = false,
    val matchedMatchChannels: List<MatchedRadarChannel> = emptyList(),
    val isLoadingMatchGoals: Boolean = false,
    val matchGoals: List<MatchGoalEvent> = emptyList(),
    val appTrendingItems: List<LocalTrendingMedia<Any>> = emptyList(), // Weekly top trending Movies & Series on the app (Firestore)
    val recentlyAdded: List<Any> = emptyList(),
    val recentlyAddedMovies: List<Movie> = emptyList(),
    val recentlyAddedSeries: List<Series> = emptyList(),
    val favoriteChannels: List<LiveStream> = emptyList(),
    val kidsLiveChannels: List<LiveStream> = emptyList(),
    val kidsHomeLivePackageName: String? = null,
    val favoriteVod: List<Any> = emptyList(),
    val topRatedMovies: List<Movie> = emptyList(),
    val topRatedSeries: List<Series> = emptyList(),
    val categoryRows: List<HomeCategoryRow> = emptyList(),
    val turkishItems: List<Any> = emptyList(),
    val arabicDramaItems: List<Any> = emptyList(),
    val becauseYouWatched: List<Any> = emptyList(),
    val becauseYouWatchedAnchor: String? = null,
    val heroLogoUrls: Map<String, String?> = emptyMap()
)

data class TrendingItem<T>(
    val tmdbId: Int,
    val title: String,
    val overview: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val releaseDate: String?,
    val voteAverage: Double,
    val genreIds: List<Int> = emptyList(),
    val genres: List<String> = emptyList(),
    val localMatch: T? = null // Matched Movie or Series entity
)

data class DashboardProviderHealth(
    val expirationDate: Long? = null,
    val status: String = "",
    val maxConnections: Int = 0
)
