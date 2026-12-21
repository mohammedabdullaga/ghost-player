package com.eliteprime.app.ui.tv

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.AppBackground
import com.eliteprime.app.ui.tv.core.ElitPrimeTvTheme
import com.eliteprime.app.ui.tv.core.LocalTvFocusManager
import com.eliteprime.app.ui.tv.navigation.TvAppNavigation

@Composable
fun TvMainShell(
    playerEngine: PlayerEngine,
    globalPlayerState: GlobalPlayerState,
    startDestination: String
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ""

    // Global focus lock while an in-app overlay/popup is open
    val isOverlayActive = remember { mutableStateOf(false) }

    val mode by globalPlayerState.mode.collectAsStateWithLifecycle()
    val isFullScreen = mode == PlayerViewMode.FULLSCREEN
    val isPlayerRoute = currentRoute.startsWith("player/")
    val isLiveRoute = currentRoute == "live"

    CompositionLocalProvider(LocalTvFocusManager provides isOverlayActive) {
        ElitPrimeTvTheme {
            Box(modifier = Modifier.fillMaxSize()) {
                AppBackground(
                    modifier = Modifier.fillMaxSize(),
                    isTransparent = isFullScreen && (isPlayerRoute || isLiveRoute)
                ) { }

                TvAppNavigation(
                    navController = navController,
                    playerEngine = playerEngine,
                    globalPlayerState = globalPlayerState,
                    startDestination = startDestination,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
