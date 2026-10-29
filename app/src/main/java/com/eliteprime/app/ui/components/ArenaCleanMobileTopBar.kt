package com.eliteprime.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eliteprime.app.R

@Composable
fun ArenaCleanMobileTopBar(
    onToggleOrientation: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // App Logo
        ArenaLiveLogo(modifier = Modifier.height(26.dp))

        // Utility actions
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(onClick = onToggleOrientation, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.ScreenRotation, "Orientation", tint = Color(0xFF00E5FF))
            }
            IconButton(onClick = onSearchClick, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Search, "Search", tint = Color.White)
            }
            IconButton(onClick = onSettingsClick, modifier = Modifier.size(28.dp)) {
                Icon(Icons.Default.Settings, "Settings", tint = Color.White)
            }
        }
    }
}
