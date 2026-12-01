package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.ui.components.AppBackground
import com.eliteprime.app.ui.components.ContinueWatchingCard
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.tv.core.*
import com.eliteprime.app.util.DeviceRenderProfile

@Composable
fun TvHistoryGridScreen(
    onBack: () -> Unit,
    onNavigateToMovieDetails: (Long) -> Unit,
    onNavigateToSeriesDetails: (Long) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val isLite = DeviceRenderProfile.isLiteMode()
    val firstItemFocusRequester = remember { FocusRequester() }
    var hasFocusedFirst by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.continueWatching.isNotEmpty()) {
        if (uiState.continueWatching.isNotEmpty() && !hasFocusedFirst) {
            hasFocusedFirst = true
            kotlinx.coroutines.delay(50)
            runCatching { firstItemFocusRequester.requestFocus() }
        }
    }

    var historyToRemove by remember { mutableStateOf<PlaybackHistory?>(null) }

    BackHandler { onBack() }

    if (historyToRemove != null) {
        val target = historyToRemove!!
        com.eliteprime.app.ui.components.TvConfirmDialog(
            title = stringResource(R.string.history_remove_title),
            message = stringResource(R.string.history_remove_msg, target.name),
            confirmText = stringResource(R.string.generic_remove),
            confirmColor = Color(0xFFEF5350),
            icon = androidx.compose.material.icons.Icons.Default.Delete,
            onConfirm = {
                viewModel.removeFromHistory(target)
                historyToRemove = null
            },
            onDismiss = { historyToRemove = null }
        )
    }

    AppBackground(isTransparent = !isLite) {
        Column(modifier = Modifier.fillMaxSize().padding(56.dp)) {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp
            )

            Spacer(modifier = Modifier.height(32.dp))

            TvGlassPane(modifier = Modifier.fillMaxSize()) {
                if (uiState.continueWatching.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.home_history_empty), color = TvColors.TextTertiary)
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        contentPadding = PaddingValues(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        items(uiState.continueWatching.size) { index ->
                            val history = uiState.continueWatching[index]
                            Box(
                                modifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier
                            ) {
                                ContinueWatchingCard(
                                    history = history,
                                    onClick = {
                                        if (history.type == "movie") {
                                            onNavigateToMovieDetails(history.streamId)
                                        } else {
                                            val seriesId = history.seriesId ?: history.streamId
                                            onNavigateToSeriesDetails(seriesId)
                                        }
                                    },
                                    onLongClick = { historyToRemove = history }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
