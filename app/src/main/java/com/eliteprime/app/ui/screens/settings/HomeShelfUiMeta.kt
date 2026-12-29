package com.eliteprime.app.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.ui.graphics.vector.ImageVector
import com.eliteprime.app.R
import com.eliteprime.app.domain.model.HomeShelfId

data class HomeShelfUiMetadata(
    @StringRes val titleRes: Int,
    @StringRes val descRes: Int,
    val icon: ImageVector,
    val isExtra: Boolean
)

fun HomeShelfId.uiMetadata(): HomeShelfUiMetadata = when (this) {
    HomeShelfId.HERO_STAGE -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_hero_title,
        descRes = R.string.home_shelf_hero_desc,
        icon = Icons.Default.ViewCarousel,
        isExtra = false
    )
    HomeShelfId.EXPLORE_BY_BRAND -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_brands_title,
        descRes = R.string.home_shelf_brands_desc,
        icon = Icons.Default.Subscriptions,
        isExtra = false
    )
    HomeShelfId.TOP_MATCHES -> HomeShelfUiMetadata(
        titleRes = R.string.home_top_matches_title,
        descRes = R.string.home_shelf_matches_desc,
        icon = Icons.Default.SportsSoccer,
        isExtra = false
    )
    HomeShelfId.TRENDING_NOW -> HomeShelfUiMetadata(
        titleRes = R.string.trending_row_home_title,
        descRes = R.string.home_shelf_trending_desc,
        icon = Icons.Default.Whatshot,
        isExtra = false
    )
    HomeShelfId.CONTINUE_WATCHING -> HomeShelfUiMetadata(
        titleRes = R.string.home_continue_watching,
        descRes = R.string.home_shelf_continue_watching_desc,
        icon = Icons.Default.History,
        isExtra = false
    )
    HomeShelfId.RECENTLY_ADDED -> HomeShelfUiMetadata(
        titleRes = R.string.home_recently_added,
        descRes = R.string.home_shelf_recently_added_desc,
        icon = Icons.Default.NewReleases,
        isExtra = false
    )
    HomeShelfId.FAVORITE_CHANNELS -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_favorite_channels,
        descRes = R.string.home_shelf_favorite_channels_desc,
        icon = Icons.Default.LiveTv,
        isExtra = true
    )
    HomeShelfId.FAVORITE_VOD -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_favorite_vod,
        descRes = R.string.home_shelf_favorite_vod_desc,
        icon = Icons.Default.Favorite,
        isExtra = true
    )
    HomeShelfId.TOP_RATED_MOVIES -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_top_rated_movies,
        descRes = R.string.home_shelf_top_rated_movies_desc,
        icon = Icons.Default.Star,
        isExtra = true
    )
    HomeShelfId.TOP_RATED_SERIES -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_top_rated_series,
        descRes = R.string.home_shelf_top_rated_series_desc,
        icon = Icons.Default.AutoAwesome,
        isExtra = true
    )
    HomeShelfId.RECENTLY_ADDED_MOVIES -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_recent_movies,
        descRes = R.string.home_shelf_recent_movies_desc,
        icon = Icons.Default.Movie,
        isExtra = true
    )
    HomeShelfId.RECENTLY_ADDED_SERIES -> HomeShelfUiMetadata(
        titleRes = R.string.home_shelf_recent_series,
        descRes = R.string.home_shelf_recent_series_desc,
        icon = Icons.Default.Tv,
        isExtra = true
    )
}
