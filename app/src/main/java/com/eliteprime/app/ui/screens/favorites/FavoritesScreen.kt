package com.eliteprime.app.ui.screens.favorites

import androidx.compose.runtime.Composable
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.screens.myarea.MyAreaScreen
import com.eliteprime.app.ui.screens.myarea.MyAreaTab
import com.eliteprime.app.ui.screens.myarea.MyAreaViewModel

typealias FavoritesViewModel = MyAreaViewModel

@Composable
fun FavoritesScreen(
    onBack: () -> Unit,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onChannelClick: (LiveStream) -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToLiveTv: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {}
) {
    MyAreaScreen(
        initialTab = MyAreaTab.FAVORITES,
        onBack = onBack,
        onMovieClick = onMovieClick,
        onSeriesClick = onSeriesClick,
        onChannelClick = onChannelClick,
        onNavigateToHome = onNavigateToHome,
        onNavigateToLiveTv = onNavigateToLiveTv,
        onNavigateToMovies = onNavigateToMovies,
        onNavigateToSeries = onNavigateToSeries,
        onNavigateToFavorites = {},
        onNavigateToSearch = onNavigateToSearch,
        onNavigateToSettings = onNavigateToSettings
    )
}
