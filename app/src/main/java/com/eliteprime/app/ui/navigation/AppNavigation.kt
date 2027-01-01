package com.eliteprime.app.ui.navigation

import android.net.Uri
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.eliteprime.app.util.isTelevisionDevice
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.MeemCleanMobileTopBar
import com.eliteprime.app.ui.components.MeemMobileBottomBar
import com.eliteprime.app.ui.components.edgeSwipeToBack
import com.eliteprime.app.ui.screens.brands.BrandCatalogScreen
import com.eliteprime.app.ui.screens.home.HomeScreen
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.catchup.MobileCatchUpScreen
import com.eliteprime.app.ui.screens.live.MobileLiveTvScreen
import com.eliteprime.app.ui.screens.live.LiveViewModel
import com.eliteprime.app.ui.screens.login.LoginScreen
import com.eliteprime.app.ui.screens.login.LoginViewModel
import com.eliteprime.app.ui.screens.movies.BrandMoviesScreen
import com.eliteprime.app.ui.screens.movies.MovieScreen
import com.eliteprime.app.ui.screens.movies.MovieViewModel
import com.eliteprime.app.ui.screens.search.SearchResultFilter
import com.eliteprime.app.ui.screens.series.BrandSeriesScreen
import com.eliteprime.app.ui.screens.series.SeriesScreen
import com.eliteprime.app.ui.screens.series.SeriesViewModel
import com.eliteprime.app.ui.screens.search.SearchScreen
import com.eliteprime.app.ui.screens.search.SearchViewModel
import com.eliteprime.app.ui.screens.player.PlayerScreen
import com.eliteprime.app.ui.screens.player.PlayerViewModel
import com.eliteprime.app.ui.screens.settings.SettingsScreen
import com.eliteprime.app.ui.screens.settings.SettingsViewModel
import com.eliteprime.app.ui.screens.details.MovieDetailsScreen
import com.eliteprime.app.ui.screens.details.MovieDetailViewModel
import com.eliteprime.app.ui.screens.details.SeriesDetailsScreen
import com.eliteprime.app.ui.screens.details.SeriesDetailsViewModel
import com.eliteprime.app.ui.screens.downloads.DownloadsScreen
import com.eliteprime.app.ui.screens.myarea.MyAreaScreen
import com.eliteprime.app.ui.screens.myarea.MyAreaTab
import com.eliteprime.app.ui.screens.radar.RadarScreen
import com.eliteprime.app.ui.screens.category.VodCategoryDetailScreen
import com.eliteprime.app.ui.screens.downloads.DownloadViewModel
import com.eliteprime.app.domain.model.DownloadContentType
import com.eliteprime.app.ui.screens.dashboard.ContinueWatchingGridScreen
import com.eliteprime.app.ui.screens.trending.TrendingScreen
import com.eliteprime.app.data.repository.PreferenceRepository
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.objectbox.BoxStore
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Episode_
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.personalization.TastePersonalizationRepository
import com.eliteprime.app.ui.screens.onboarding.TasteOnboardingScreen
import com.eliteprime.app.ui.theme.LocalActiveProfile

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppNavigationEntryPoint {
    fun boxStore(): BoxStore
    fun tastePersonalizationRepository(): TastePersonalizationRepository
}

@Composable
fun AppNavigation(
    navController: NavHostController,
    playerEngine: PlayerEngine,
    globalPlayerState: GlobalPlayerState,
    preferenceRepository: PreferenceRepository,
    lastDestinationStore: LastDestinationStore,
    modifier: Modifier = Modifier,
    startDestination: String = "login",
    skipLastDestinationRestore: Boolean = false
) {
    val appContext = LocalContext.current.applicationContext
    val isTv = LocalContext.current.isTelevisionDevice()
    val defaultLanding = "home"
    val tasteRepo = rememberSaveable(Unit) { true }.let {
        runCatching {
            EntryPointAccessors.fromApplication(appContext, AppNavigationEntryPoint::class.java)
                .tastePersonalizationRepository()
        }.getOrNull()
    }
    val needsFirstLaunchOnboarding = rememberSaveable(startDestination) {
        startDestination == defaultLanding && tasteRepo != null && !tasteRepo.isOnboardingResolved()
    }

    val initialRestoreRoute = rememberSaveable(startDestination, needsFirstLaunchOnboarding, skipLastDestinationRestore) {
        if (startDestination == defaultLanding && !needsFirstLaunchOnboarding && !skipLastDestinationRestore) {
            lastDestinationStore.resolveRestoreRoute(isTv = isTv).orEmpty()
        } else {
            ""
        }
    }.ifBlank { null }
    val isBootstrappingState = rememberSaveable(startDestination, needsFirstLaunchOnboarding, skipLastDestinationRestore) {
        mutableStateOf(initialRestoreRoute != null)
    }
    val effectiveStartDestination = when {
        needsFirstLaunchOnboarding -> "onboarding"
        initialRestoreRoute != null -> LastDestinationStore.BOOTSTRAP_ROUTE
        else -> startDestination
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
                currentRoute != "onboarding" &&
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
        isTv = isTv,
        isBootstrapping = isBootstrappingState.value
    )

    val stopPlayerAndNavigate = { route: String ->
        FirebaseCrashlytics.getInstance().log("Nav: StopPlayer -> $route")
        globalPlayerState.hide()
        playerEngine.stop()
        if (route in listOf("home", "live", "radar", "catchup", "movies", "series", "favorites")) {
            navController.navigate(route) {
                popUpTo(defaultLanding) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    val navigateToHome = {
        FirebaseCrashlytics.getInstance().log("Nav: Home/Hub")
        globalPlayerState.hide()
        playerEngine.stop()
        navController.navigate(defaultLanding) {
            popUpTo(defaultLanding) { inclusive = false }
            launchSingleTop = true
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
            // Series: Smart continue watching
            // Immediately open episode in player, but backstack takes user to series details
            var targetSeriesId = history.seriesId ?: 0L
            if (targetSeriesId == 0L) {
                val boxStore = runCatching {
                    EntryPointAccessors.fromApplication(context.applicationContext, AppNavigationEntryPoint::class.java).boxStore()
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
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isPlayerRoute = currentRoute?.startsWith("player/") == true
    val showMobileShell = isPortrait &&
        currentRoute != null &&
        currentRoute != "login" &&
        currentRoute != "onboarding" &&
        currentRoute != LastDestinationStore.BOOTSTRAP_ROUTE &&
        !isPlayerRoute

    // The video is drawn by GlobalPlayerHost which sits BEHIND this navigation layer (see MainShell).
    // The Scaffold must be transparent whenever the global player is visible, otherwise its
    // opaque container paints over the video surface (black screen with only controls/audio).
    val globalPlayerMode by globalPlayerState.mode.collectAsState()
    val isGlobalPlayerVisible = isPlayerRoute || globalPlayerMode != PlayerViewMode.HIDDEN

    val navGraphBuilder: NavGraphBuilder.() -> Unit = {
        composable(LastDestinationStore.BOOTSTRAP_ROUTE) {
            LaunchBootstrapScreen(
                navController = navController,
                lastDestinationStore = lastDestinationStore,
                targetRoute = initialRestoreRoute,
                isBootstrappingState = isBootstrappingState
            )
        }
        composable("login") {
            LoginScreen(viewModel = hiltViewModel<LoginViewModel>(), onLoginSuccess = {
                val targetRoute = if (tasteRepo != null && !tasteRepo.isOnboardingResolved()) {
                    "onboarding"
                } else {
                    defaultLanding
                }
                navController.navigate(targetRoute) {
                    popUpTo("login") { inclusive = true }
                }
            })
        }
        composable("onboarding") {
            TasteOnboardingScreen(
                onFinished = {
                    navController.navigate(defaultLanding) {
                        popUpTo("onboarding") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }
        composable("home") {
            HomeScreen(
                viewModel = hiltViewModel<DashboardViewModel>(),
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToTrending = { navController.navigate("trending") },
                onNavigateToDownloads = { stopPlayerAndNavigate("downloads") },
                onNavigateToFavorites = { stopPlayerAndNavigate("my_area") },
                onNavigateToContinueWatching = { navController.navigate("my_area?tab=continue_watching") },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel ->
                    val safeTitle = channel.name.ifBlank { "Live" }
                    navController.navigate("player/${channel.id}/live/${Uri.encode(safeTitle)}")
                },
                onCategoryClick = { catId, catName, type ->
                    navController.navigate("vod_category_detail/$type/$catId/${Uri.encode(catName)}")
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
                isTv = isTv,
                onBack = { navController.popBackStack() },
                onPlayChannel = { streamId, title, fromPortrait ->
                    val safeTitle = title.ifBlank { "Live" }
                    val fromParam = if (fromPortrait) "brand_portrait" else "brand"
                    navController.navigate("player/$streamId/live/${Uri.encode(safeTitle)}?from=$fromParam")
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
                isTv = isTv,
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
                isTv = isTv,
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
            TrendingScreen(
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") }
            )
        }
        composable("live") {
            MobileLiveTvScreen(
                onBack = { navController.popBackStack() },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = { stopPlayerAndNavigate("my_area") },
                onPlayChannel = { channel, fromPortrait ->
                    // Title is a required path segment; never navigate with an empty one
                    val title = channel.name.ifBlank { "Live" }
                    val fromParam = if (fromPortrait) "live_portrait" else "live_preview"
                    navController.navigate("player/${channel.id}/live/${Uri.encode(title)}?from=$fromParam")
                },
                onDynamicBrandCardClick = { card ->
                    navController.navigate("dynamic_brand_card/${card.id}")
                }
            )
        }
        composable("catchup") {
            MobileCatchUpScreen(
                onBack = { navController.popBackStack() },
                onPlayCatchUp = { channelId, title, primaryUrl, fromPortrait, startEpochSec, endEpochSec, rawServerStart ->
                    val safeTitle = title.ifBlank { "Catch-Up" }
                    val fromParam = if (fromPortrait) "catchup_portrait" else "catchup_landscape"
                    val encRawStart = rawServerStart?.let { Uri.encode(it) } ?: ""
                    navController.navigate("player/$channelId/catchup/${Uri.encode(safeTitle)}?url=${Uri.encode(primaryUrl)}&from=$fromParam&start=$startEpochSec&end=$endEpochSec&rawStart=$encRawStart")
                },
                onNavigateToHome = navigateToHome,
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = { stopPlayerAndNavigate("my_area") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") }
            )
        }
        composable("radar") {
            RadarScreen(
                onPlayChannel = { matched ->
                    val title = matched.stream.name.ifBlank { "Live" }
                    val autoPrompt = !matched.isArabicChannel
                    navController.navigate("player/${matched.stream.id}/live/${Uri.encode(title)}?from=radar&autoPromptSync=$autoPrompt")
                },
                onMovieClick = { movieId -> navController.navigate("movie_details/$movieId") },
                onSeriesClick = { seriesId -> navController.navigate("series_details/$seriesId") },
                onNavigateToHome = navigateToHome,
                onNavigateToLive = { stopPlayerAndNavigate("live") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToMyArea = { stopPlayerAndNavigate("my_area") },
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onSearchTeam = { team ->
                    stopPlayerAndNavigate("search?query=${Uri.encode(team)}&filter=LIVE_TV")
                }
            )
        }
        composable("movies") {
            MovieScreen(
                onBack = { navController.popBackStack() },
                onNavigateToHome = navigateToHome,
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = { stopPlayerAndNavigate("my_area") },
                onMovieClick = { movie ->
                    navController.navigate("movie_details/${movie.id}")
                },
                onPlayMovie = { movie ->
                    navController.navigate("player/${movie.id}/movie/${Uri.encode(movie.name)}")
                },
                onCategoryClick = { catId, catName ->
                    navController.navigate("vod_category_detail/movie/$catId/${Uri.encode(catName)}")
                },
                onVodBrandClick = { brandId ->
                    navController.navigate("brand_movies/${Uri.encode(brandId)}")
                },
                onDynamicBrandCardClick = { card ->
                    navController.navigate("dynamic_brand_card/${card.id}")
                },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }
        composable(
            route = "brand_movies/{brandId}",
            arguments = listOf(navArgument("brandId") { type = NavType.StringType })
        ) {
            BrandMoviesScreen(
                isTv = isTv,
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
        composable("series") {
            SeriesScreen(
                onBack = { navController.popBackStack() },
                onNavigateToHome = navigateToHome,
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToFavorites = { stopPlayerAndNavigate("my_area") },
                onSeriesClick = { series ->
                    navController.navigate("series_details/${series.id}")
                },
                onCategoryClick = { catId, catName ->
                    navController.navigate("vod_category_detail/series/$catId/${Uri.encode(catName)}")
                },
                onSeriesBrandClick = { brandId ->
                    navController.navigate("brand_series/${Uri.encode(brandId)}")
                },
                onDynamicBrandCardClick = { card ->
                    navController.navigate("dynamic_brand_card/${card.id}")
                },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }
        composable(
            route = "brand_series/{brandId}",
            arguments = listOf(navArgument("brandId") { type = NavType.StringType })
        ) {
            BrandSeriesScreen(
                isTv = isTv,
                onBack = { navController.popBackStack() },
                onSeriesClick = { series ->
                    navController.navigate("series_details/${series.id}")
                }
            )
        }
        composable(
            route = "vod_category_detail/{type}/{catId}/{catName}",
            arguments = listOf(
                navArgument("type") { type = NavType.StringType },
                navArgument("catId") { type = NavType.StringType },
                navArgument("catName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val type = backStackEntry.arguments?.getString("type") ?: "movie"
            val catId = backStackEntry.arguments?.getString("catId") ?: ""
            val catName = backStackEntry.arguments?.getString("catName") ?: ""
            VodCategoryDetailScreen(
                contentType = type,
                categoryId = catId,
                categoryName = catName,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") }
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
            VodCategoryDetailScreen(
                contentType = "movie",
                categoryId = catId,
                categoryName = catName,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") }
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
            VodCategoryDetailScreen(
                contentType = "series",
                categoryId = catId,
                categoryName = catName,
                onBack = { navController.popBackStack() },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") }
            )
        }
        composable(
            route = "my_area?tab={tab}",
            arguments = listOf(
                navArgument("tab") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = "favorites"
                }
            )
        ) { backStackEntry ->
            val tabParam = backStackEntry.arguments?.getString("tab")
            val initialTab = if (tabParam == "continue_watching") MyAreaTab.CONTINUE_WATCHING else MyAreaTab.FAVORITES
            MyAreaScreen(
                initialTab = initialTab,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel -> navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}") },
                onNavigateToMovieDetails = { id -> navController.navigate("movie_details/$id") },
                onNavigateToSeriesDetails = { id -> navController.navigate("series_details/$id") },
                onNavigateToHome = navigateToHome,
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = {},
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }
        composable("my_area") {
            MyAreaScreen(
                initialTab = MyAreaTab.FAVORITES,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel -> navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}") },
                onNavigateToMovieDetails = { id -> navController.navigate("movie_details/$id") },
                onNavigateToSeriesDetails = { id -> navController.navigate("series_details/$id") },
                onNavigateToHome = navigateToHome,
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = {},
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }
        composable("favorites") {
            MyAreaScreen(
                initialTab = MyAreaTab.FAVORITES,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel -> navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}") },
                onNavigateToMovieDetails = { id -> navController.navigate("movie_details/$id") },
                onNavigateToSeriesDetails = { id -> navController.navigate("series_details/$id") },
                onNavigateToHome = navigateToHome,
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToRadar = { stopPlayerAndNavigate("radar") },
                onNavigateToCatchUp = { stopPlayerAndNavigate("catchup") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = {},
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }
        composable(
            "movie_details/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) {
            MovieDetailsScreen(
                onBack = { navController.popBackStack() },
                onPlay = { m ->
                    navController.navigate("player/${m.id}/movie/${Uri.encode(m.name)}")
                },
                onMovieClick = { m ->
                    navController.navigate("movie_details/${m.id}")
                },
                onPlayLocal = { id, path, name ->
                    val uri = if (path.contains("://")) path else "file://$path"
                    navController.navigate("player/$id/movie/${Uri.encode(name)}?url=${Uri.encode(uri)}")
                }
            )
        }
        composable(
            "series_details/{id}",
            arguments = listOf(navArgument("id") { type = NavType.LongType })
        ) { backStackEntry ->
            SeriesDetailsScreen(
                onBack = { navController.popBackStack() },
                onPlayEpisode = { episode, title ->
                    navController.navigate("player/${episode.id}/series/${Uri.encode(title)}")
                },
                onPlayLocal = { id, path, name ->
                    val uri = if (path.contains("://")) path else "file://$path"
                    navController.navigate("player/$id/series/${Uri.encode(name)}?url=${Uri.encode(uri)}")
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
            SearchScreen(
                initialQuery = initialQuery,
                initialFilter = initialFilter,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel -> navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}") }
            )
        }
        composable("downloads") {
            DownloadsScreen(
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
            MyAreaScreen(
                initialTab = MyAreaTab.CONTINUE_WATCHING,
                onBack = { navController.popBackStack() },
                onMovieClick = { movie -> navController.navigate("movie_details/${movie.id}") },
                onSeriesClick = { series -> navController.navigate("series_details/${series.id}") },
                onChannelClick = { channel -> navController.navigate("player/${channel.id}/live/${Uri.encode(channel.name)}") },
                onNavigateToMovieDetails = { id -> navController.navigate("movie_details/$id") },
                onNavigateToSeriesDetails = { id -> navController.navigate("series_details/$id") },
                onNavigateToHome = navigateToHome,
                onNavigateToLiveTv = { stopPlayerAndNavigate("live") },
                onNavigateToMovies = { stopPlayerAndNavigate("movies") },
                onNavigateToSeries = { stopPlayerAndNavigate("series") },
                onNavigateToFavorites = {},
                onNavigateToSearch = { stopPlayerAndNavigate("search") },
                onNavigateToSettings = { stopPlayerAndNavigate("settings") },
                onResumeHistoryItem = onResumeHistoryItem
            )
        }
        composable("settings") {
            SettingsScreen(
                onBack = navigateToHome,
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
        ) { backStackEntry ->
            val playerViewModel: PlayerViewModel = hiltViewModel()
            PlayerScreen(
                viewModel = playerViewModel, 
                playerEngine = playerViewModel.playerEngine,
                onBack = { navController.popBackStack() }
            )
        }
    }

    val isHomeRoute = currentRoute == "home" || currentRoute == defaultLanding
    val isVelvetRose = com.eliteprime.app.ui.theme.LocalBrandPalette.current.isVelvetRose
    val hideTopBar = currentRoute == "live" || 
        currentRoute == "radar" ||
        currentRoute == "catchup" ||
        currentRoute == "settings" ||
        currentRoute?.startsWith("search") == true ||
        currentRoute == "favorites" ||
        currentRoute == "continue_watching" ||
        currentRoute?.startsWith("my_area") == true ||
        currentRoute == "downloads" || 
        currentRoute?.startsWith("movie_details") == true || 
        currentRoute?.startsWith("series_details") == true ||
        currentRoute?.startsWith("vod_category_detail") == true ||
        currentRoute?.startsWith("movie_category_detail") == true ||
        currentRoute?.startsWith("series_category_detail") == true ||
        currentRoute?.startsWith("brand_catalog") == true ||
        currentRoute?.startsWith("brand_movies") == true ||
        currentRoute?.startsWith("brand_series") == true ||
        (isVelvetRose && isHomeRoute)

    Scaffold(
        containerColor = if (isGlobalPlayerVisible) Color.Transparent else com.eliteprime.app.ui.theme.AppColors.Canvas,
        topBar = {
            if (showMobileShell && !hideTopBar) {
                MeemCleanMobileTopBar(
                    onBack = if (!isHomeRoute) {
                        {
                            if (!navController.popBackStack()) {
                                navigateToHome()
                            }
                        }
                    } else null,
                    onSearchClick = { stopPlayerAndNavigate("search") }
                )
            }
        },
        bottomBar = {
            if (showMobileShell) {
                MeemMobileBottomBar(
                    currentTab = currentRoute ?: "home",
                    onTabSelected = { route ->
                        if (currentRoute != route) {
                            navController.navigate(route) {
                                popUpTo(defaultLanding) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onToggleOrientation = {
                        val targetOrientation = if (isPortrait) "LANDSCAPE" else "PORTRAIT"
                        preferenceRepository.setPreferredOrientation(targetOrientation)
                        activity?.requestedOrientation = if (isPortrait) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        val canSwipeBack = isPortrait && !isHomeRoute && currentRoute != "login" && currentRoute != "hub" && currentRoute != LastDestinationStore.BOOTSTRAP_ROUTE && currentRoute != null

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    bottom = if (showMobileShell) innerPadding.calculateBottomPadding() else 0.dp,
                    top = if (showMobileShell && !hideTopBar) innerPadding.calculateTopPadding() else 0.dp
                )
                .edgeSwipeToBack(
                    enabled = canSwipeBack,
                    onBack = {
                        if (!navController.popBackStack()) {
                            navigateToHome()
                        }
                    }
                )
        ) {
            NavHost(
                navController = navController,
                startDestination = effectiveStartDestination,
                modifier = modifier.fillMaxSize(),
                builder = navGraphBuilder
            )
        }
    }
}
