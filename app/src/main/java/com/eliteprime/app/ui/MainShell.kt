package com.eliteprime.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.navigation.AppNavigation
import com.eliteprime.app.ui.navigation.LastDestinationStore
import com.eliteprime.app.ui.components.AppBackground

@Composable
fun MainShell(
    playerEngine: PlayerEngine,
    globalPlayerState: GlobalPlayerState,
    preferenceRepository: PreferenceRepository,
    lastDestinationStore: LastDestinationStore,
    startDestination: String = "login",
    skipLastDestinationRestore: Boolean = false
) {
    val navController = rememberNavController()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isPlayerRoute = currentRoute?.startsWith("player/") == true
    val mode by globalPlayerState.mode.collectAsStateWithLifecycle()
    val isFullScreen = isPlayerRoute || mode == PlayerViewMode.FULLSCREEN

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. App Background (Transparent when in fullscreen player mode)
        AppBackground(
            modifier = Modifier.fillMaxSize(),
            isTransparent = isFullScreen
        ) { }

        // 2. Navigation Layer (Top)
        AppNavigation(
            navController = navController,
            playerEngine = playerEngine,
            globalPlayerState = globalPlayerState,
            preferenceRepository = preferenceRepository,
            lastDestinationStore = lastDestinationStore,
            startDestination = startDestination,
            skipLastDestinationRestore = skipLastDestinationRestore,
            modifier = Modifier.fillMaxSize()
        )
    }
}
