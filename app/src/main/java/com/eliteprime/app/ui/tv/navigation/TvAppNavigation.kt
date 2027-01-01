package com.eliteprime.app.ui.tv.navigation

import android.net.Uri
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.domain.model.DownloadContentType
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.ui.screens.brands.BrandCatalogScreen
import com.eliteprime.app.ui.screens.dashboard.ContinueWatchingGridScreen
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.downloads.DownloadsScreen
import com.eliteprime.app.ui.screens.home.HomeScreen
import com.eliteprime.app.ui.screens.login.LoginScreen
import com.eliteprime.app.ui.screens.login.LoginViewModel
import com.eliteprime.app.ui.screens.movies.BrandMoviesScreen
import com.eliteprime.app.ui.screens.series.BrandSeriesScreen
import com.eliteprime.app.ui.screens.myarea.MyAreaTab
import com.eliteprime.app.ui.screens.player.PlayerScreen
import com.eliteprime.app.ui.screens.player.PlayerViewModel
import com.eliteprime.app.ui.screens.search.SearchResultFilter
import com.eliteprime.app.ui.tv.screens.*
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.objectbox.BoxStore
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Episode_
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.ui.navigation.LastDestinationStore
import com.eliteprime.app.ui.navigation.LaunchBootstrapScreen
import com.eliteprime.app.ui.navigation.RememberLastDestinationEffect
import com.eliteprime.app.ui.theme.LocalActiveProfile

@EntryPoint
@InstallIn(SingletonComponent::class)
interface TvAppNavigationEntryPoint {
    fun boxStore(): BoxStore
}

/**
 * TV Specific Navigation.
 * Standardized for TV UX using TV Material components.
 */
@Composable
fun TvAppNavigation(
    navController: NavHostController,
    playerEngine: PlayerEngine,
    globalPlayerState: GlobalPlayerState,
    lastDestinationStore: LastDestinationStore,
    modifier: Modifier = Modifier,
    startDestination: String = "login",
    skipLastDestinationRestore: Boolean = false
) {
    val defaultLanding = "home"

    val initialRestoreRoute = rememberSaveable(startDestination, skipLastDestinationRestore) {
        if (startDestination == defaultLanding && !skipLastDestinationRestore) {
            lastDestinationStore.resolveRestoreRoute(isTv = true).orEmpty()
        } else {
            ""
        }
    }.ifBlank { null }
    val isBootstrappingState = rememberSaveable(startDestination, skipLastDestinationRestore) {
        mutableStateOf(initialRestoreRoute != null)
    }
    val effectiveStartDestination = if (initialRestoreRoute != null) {
        LastDestinationStore.BOOTSTRAP_ROUTE
    } else {
        startDestination
    }

    val activeProfileId = LocalActiveProfile.current.id
    var lastAppliedProfileId by rememberSaveable { mutableStateOf(activeProfileId) }
    LaunchedEffect(activeProfileId) {
        if (activeProfileId != lastAppliedProfileId) {
            lastAppliedProfileId = activeProfileId
            globalPlayerState.hide()
            playerEngine.stop()
            lastDestinationStore.clear()
            val currentRoute = navController.currentDestination?.route
            if (startDestination == defaultLanding &&
                currentRoute != null &&
                currentRoute != "login" &&
                (currentRoute != defaultLanding || navController.previousBackStackEntry != null)
            ) {
                navController.navigate(defaultLanding) {
                    popUpTo(navController.graph.id) {
                        inclusive = true
                        saveState = false
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            }
        }
    }

    RememberLastDestinationEffect(
        navController = navController,
        lastDestinationStore = lastDestinationStore,
        isTv = true,
        isBootstrapping = isBootstrappingState.value
    )

    val stopPlayerAndNavigate = { route: String ->
        globalPlayerState.hide()
        playerEngine.stop()
        navController.navigate(route) {
            popUpTo(defaultLanding) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val context = LocalContext.current

    val onResumeHistoryItem: (PlaybackHistory) -> Unit = { history ->
        globalPlayerState.hide()
        playerEngine.stop()
        val cleanName = history.name.ifBlank { if (history.type == "movie") "Movie" else "Series" }
        if (history.type == "movie") {
            navController.navigate("player/${history.streamId}/movie/${Uri.encode(cleanName)}")
        } else {
            var targetSeriesId = history.seriesId ?: 0L
            if (targetSeriesId == 0L) {
                val boxStore = runCatching {
                    EntryPointAccessors.fromApplication(context.applicationContext, TvAppNavigationEntryPoint::class.java).boxStore()
                }.getOrNull()
                if (boxStore != null) {
                    val epBox = boxStore.boxFor(Episode::class.java)
                    val ep = runCatching { epBox.get(history.streamId) }.getOrNull()
                        ?: runCatching {
                            epBox.query().equal(Episode_.streamId, history.streamId).build().use { it.findFirst() }
                        }.getOrNull()
                    if (ep != null && ep.seriesId != 0L) {
                        targetSeriesId = ep.seriesId
                    }
                }
            }
            if (targetSeriesId == 0L) {
                targetSeriesId = history.streamId
            }
            navController.navigate("series_details/$targetSeriesId")
            navController.navigate("player/${history.streamId}/series/${Uri.encode(cleanName)}")
        }
    }

    val navigateToHomeOrHub = {
        globalPlayerState.hide()
        playerEngine.stop()
        if (!navController.popBackStack(defaultLanding, inclusive = false)) {
            navController.navigate(defaultLanding) {
                popUpTo(defaultLanding) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = effectiveStartDestination,
        modifier = modifier,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None }
    ) {
        composable(LastDestinationStore.BOOTSTRAP_ROUTE) {
            LaunchBootstrapScreen(
                navController = navController,
                lastDestinationStore = lastDestinationStore,
                targetRoute = initialRestoreRoute,
                isBootstrappingState = isBootstrappingState
            )
        }

        composable("login") {
            TvLoginScreen(onLoginSuccess = {
                navController.navigate(defaultLanding) {
                    popUpTo("login") { inclusive = true }
                }
            })
        }

        composable("home") {
            HomeScreen(
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToTrending = { stopPlayerAndNavigate("trending") },
                onNavigateToFavorites = { stopPlayerAndNavigate("trending") },
                onNavigateToDownloads = { navController.navigate("downloads") },
                onNavigateToContinueWatching = { stopPlayerAndNavigate("continue_watching") },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel ->
                    val safeTitle = channel.name.ifBlank { "Live" }
                    navController.navigate("player/${channel.id}/live/${Uri.encode(safeTitle)}")
                },
                onCategoryClick = { catId, catName, type ->
                    if (type == "series") {
                        navController.navigate("series_category_detail/$catId/${Uri.encode(catName)}")
                    } else {
                        navController.navigate("movie_category_detail/$catId/${Uri.encode(catName)}")
                    }
                },
                onResumeHistoryItem = onResumeHistoryItem,
                onPlayMatchChannel = { matched ->
                    val title = matched.stream.name.ifBlank { "Live" }
                    val autoPrompt = !matched.isArabicChannel
                    navController.navigate("player/${matched.stream.id}/live/${Uri.encode(title)}?from=radar&autoPromptSync=$autoPrompt")
                },
                onSearchTeam = { team ->
                    stopPlayerAndNavigate("search?query=${Uri.encode(team)}&filter=LIVE_TV")
                },
                onBrandClick = { brandKey ->
                    navController.navigate("brand_catalog/${Uri.encode(brandKey)}")
                },
                onDynamicBrandCardClick = { card ->
                    navController.navigate("dynamic_brand_card/${card.id}")
                },
                onNavigateToRegionalHub = { hubKey ->
                    navController.navigate("curated_hub/${Uri.encode(hubKey)}")
                }
            )
        }

        composable(
            route = "brand_catalog/{brandKey}",
            arguments = listOf(navArgument("brandKey") { type = NavType.StringType })
        ) {
            BrandCatalogScreen(
                isTv = true,
                onBack = { navController.popBackStack() },
                onPlayChannel = { streamId, title, _ ->
                    val safeTitle = title.ifBlank { "Live" }
                    navController.navigate("player/$streamId/live/${Uri.encode(safeTitle)}?from=brand")
                }
            )
        }

        composable(
            route = "dynamic_brand_card/{cardId}",
            arguments = listOf(navArgument("cardId") { type = NavType.LongType })
        ) { entry ->
            val cardId = entry.arguments?.getLong("cardId") ?: 0L
            com.eliteprime.app.ui.screens.brands.DynamicBrandCardScreen(
                cardId = cardId,
                isTv = true,
                onBack = { navController.popBackStack() },
                onLiveClick = { streamId, title ->
                    val safeTitle = title.ifBlank { "Live" }
                    navController.navigate("player/$streamId/live/${Uri.encode(safeTitle)}")
                },
                onMovieClick = { movieId -> navController.navigate("movie_details/$movieId") },
                onSeriesClick = { seriesId -> navController.navigate("series_details/$seriesId") }
            )
        }

        composable(
            route = "curated_hub/{hubKey}",
            arguments = listOf(navArgument("hubKey") { type = NavType.StringType })
        ) { entry ->
            val hubKey = entry.arguments?.getString("hubKey").orEmpty()
            com.eliteprime.app.ui.screens.brands.DynamicBrandCardScreen(
                hubKey = hubKey,
                isTv = true,
                onBack = { navController.popBackStack() },
                onLiveClick = { streamId, title ->
                    val safeTitle = title.ifBlank { "Live" }
                    navController.navigate("player/$streamId/live/${Uri.encode(safeTitle)}")
                },
                onMovieClick = { movieId -> navController.navigate("movie_details/$movieId") },
                onSeriesClick = { seriesId -> navController.navigate("series_details/$seriesId") }
            )
        }

        composable("trending") {
            TvTrendingScreen(
                initialTab = MyAreaTab.FAVORITES,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel ->
                    navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}")
                },
                onNavigateToMovieDetails = { id -> navController.navigate("movie_details/$id") },
                onNavigateToSeriesDetails = { id -> navController.navigate("series_details/$id") },
                onNavigateToHome = navigateToHomeOrHub,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }

        composable("live") {
            TvLiveTvScreen(
                onBack = { navController.popBackStack() },
                onPlayChannel = { channel ->
                    navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}?from=live_guide")
                }
            )
        }

        composable("catchup") {
            TvCatchUpScreen(
                onBack = { navController.popBackStack() },
                onPlayCatchUp = { channelId, title, primaryUrl, startEpochSec, endEpochSec, rawServerStart ->
                    val safeTitle = title.ifBlank { "Catch-Up" }
                    val encRawStart = rawServerStart?.let { Uri.encode(it) } ?: ""
                    navController.navigate("player/$channelId/catchup/${Uri.encode(safeTitle)}?url=${Uri.encode(primaryUrl)}&from=catchup&start=$startEpochSec&end=$endEpochSec&rawStart=$encRawStart")
                },
                onNavigateToHome = navigateToHomeOrHub,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = { stopPlayerAndNavigate("trending") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") }
            )
        }

        composable("radar") {
            TvRadarScreen(
                onPlayChannel = { matched ->
                    val title = matched.stream.name.ifBlank { "Live" }
                    val autoPrompt = !matched.isArabicChannel
                    navController.navigate("player/${matched.stream.id}/live/${Uri.encode(title)}?from=radar&autoPromptSync=$autoPrompt")
                },
                onMovieClick = { movieId -> navController.navigate("movie_details/$movieId") },
                onSeriesClick = { seriesId -> navController.navigate("series_details/$seriesId") },
                onNavigateToHome = navigateToHomeOrHub,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = { stopPlayerAndNavigate("trending") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onSearchTeam = { team ->
                    stopPlayerAndNavigate("search?query=${Uri.encode(team)}&filter=LIVE_TV")
                }
            )
        }

        composable("movies") {
            TvMovieScreen(
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    navController.navigate("movie_details/${movie.id}")
                },
                onCategoryClick = { catId, catName ->
                    navController.navigate("movie_category_detail/$catId/${Uri.encode(catName)}")
                },
                onVodBrandClick = { brandId ->
                    navController.navigate("brand_movies/${Uri.encode(brandId)}")
                },
                onDynamicBrandCardClick = { card ->
                    navController.navigate("dynamic_brand_card/${card.id}")
                },
                onNavigateToHome = navigateToHomeOrHub,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = { stopPlayerAndNavigate("trending") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }

        composable(
            route = "brand_movies/{brandId}",
            arguments = listOf(navArgument("brandId") { type = NavType.StringType })
        ) {
            BrandMoviesScreen(
                isTv = true,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    navController.navigate("movie_details/${movie.id}")
                },
                onPlayMovie = { movie ->
                    val safeTitle = movie.name.ifBlank { "Movie" }
                    navController.navigate("player/${movie.id}/movie/${Uri.encode(safeTitle)}")
                }
            )
        }

        composable(
            route = "movie_category_detail/{catId}/{catName}",
            arguments = listOf(
                navArgument("catId") { type = NavType.StringType },
                navArgument("catName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val catId = backStackEntry.arguments?.getString("catId") ?: ""
            val catName = backStackEntry.arguments?.getString("catName") ?: ""
            CategoryDetailScreen(
                categoryId = catId,
                categoryName = catName,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie ->
                    navController.navigate("movie_details/${movie.id}")
                }
            )
        }

        composable("series") {
            TvSeriesScreen(
                onBack = { navController.popBackStack() },
                onSeriesClick = { series ->
                    navController.navigate("series_details/${series.id}")
                },
                onCategoryClick = { catId, catName ->
                    navController.navigate("series_category_detail/$catId/${Uri.encode(catName)}")
                },
                onSeriesBrandClick = { brandId ->
                    navController.navigate("brand_series/${Uri.encode(brandId)}")
                },
                onDynamicBrandCardClick = { card ->
                    navController.navigate("dynamic_brand_card/${card.id}")
                },
                onNavigateToHome = navigateToHomeOrHub,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToFavorites = { stopPlayerAndNavigate("trending") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }

        composable(
            route = "brand_series/{brandId}",
            arguments = listOf(navArgument("brandId") { type = NavType.StringType })
        ) {
            BrandSeriesScreen(
                isTv = true,
                onBack = { navController.popBackStack() },
                onSeriesClick = { series ->
                    navController.navigate("series_details/${series.id}")
                }
            )
        }

        composable(
            route = "series_category_detail/{catId}/{catName}",
            arguments = listOf(
                navArgument("catId") { type = NavType.StringType },
                navArgument("catName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val catId = backStackEntry.arguments?.getString("catId") ?: ""
            val catName = backStackEntry.arguments?.getString("catName") ?: ""
            SeriesCategoryDetailScreen(
                categoryId = catId,
                categoryName = catName,
                onBack = { navController.popBackStack() },
                onSeriesClick = { series ->
                    navController.navigate("series_details/${series.id}")
                }
            )
        }

        composable(
            "movie_details/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) {
            TvMovieDetailsScreen(
                onBack = { navController.popBackStack() },
                onPlay = { m ->
                    navController.navigate("player/${m.id}/movie/${Uri.encode(m.name)}")
                },
                onMovieClick = { m ->
                    navController.navigate("movie_details/${m.id}")
                }
            )
        }

        composable(
            "series_details/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) {
            TvSeriesDetailsScreen(
                onBack = { navController.popBackStack() },
                onPlayEpisode = { episode, title ->
                    navController.navigate("player/${episode.id}/series/${Uri.encode(title)}")
                },
                onSeriesClick = { series ->
                    navController.navigate("series_details/${series.id}")
                }
            )
        }

        composable(
            route = "search?query={query}&filter={filter}",
            arguments = listOf(
                navArgument("query") {
                    type = NavType.StringType
                    defaultValue = ""
                },
                navArgument("filter") {
                    type = NavType.StringType
                    defaultValue = "ALL"
                }
            )
        ) { backStackEntry ->
            val initialQuery = backStackEntry.arguments?.getString("query").orEmpty()
            val filterArg = backStackEntry.arguments?.getString("filter").orEmpty()
            val initialFilter = runCatching { SearchResultFilter.valueOf(filterArg) }
                .getOrDefault(SearchResultFilter.ALL)
            TvSearchScreen(
                initialQuery = initialQuery,
                initialFilter = initialFilter,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel -> navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}") },
                onNavigateToHome = navigateToHomeOrHub,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = { stopPlayerAndNavigate("trending") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") }
            )
        }

        composable("settings") {
            TvSettingsScreen(
                onBack = navigateToHomeOrHub,
                onLogout = {
                    lastDestinationStore.clear()
                    navController.navigate("login") {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateToOnboarding = {
                    stopPlayerAndNavigate("onboarding")
                }
            )
        }

        composable("onboarding") {
            com.eliteprime.app.ui.screens.onboarding.TasteOnboardingScreen(
                onFinished = {
                    navController.popBackStack()
                }
            )
        }

        composable("downloads") {
            TvDownloadsScreen(
                onBack = { navController.popBackStack() },
                onPlayDownload = { download ->
                    val path = download.outputUri ?: download.outputDisplayPath ?: ""
                    if (path.isNotEmpty()) {
                        val uri = if (path.contains("://")) path else "file://$path"
                        val pType = if (download.contentType == DownloadContentType.MOVIE) "movie" else "series"
                        navController.navigate("player/${download.contentId}/$pType/${Uri.encode(download.contentName)}?url=${Uri.encode(uri)}")
                    }
                }
            )
        }

        composable("continue_watching") {
            TvTrendingScreen(
                initialTab = MyAreaTab.CONTINUE_WATCHING,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel ->
                    navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}")
                },
                onNavigateToMovieDetails = { id -> navController.navigate("movie_details/$id") },
                onNavigateToSeriesDetails = { id -> navController.navigate("series_details/$id") },
                onNavigateToHome = navigateToHomeOrHub,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }

        composable(
            "player/{id}/{type}/{title}?url={url}&from={from}&start={start}&end={end}&rawStart={rawStart}&autoPromptSync={autoPromptSync}",
            arguments = listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("type") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType },
                navArgument("url") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("from") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("start") {
                    type = NavType.LongType
                    defaultValue = 0L
                },
                navArgument("end") {
                    type = NavType.LongType
                    defaultValue = 0L
                },
                navArgument("rawStart") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("autoPromptSync") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) {
            val playerViewModel: PlayerViewModel = hiltViewModel()
            PlayerScreen(
                viewModel = playerViewModel,
                playerEngine = playerViewModel.playerEngine,
                onBack = { navController.popBackStack() }
            )
        }
    }
}