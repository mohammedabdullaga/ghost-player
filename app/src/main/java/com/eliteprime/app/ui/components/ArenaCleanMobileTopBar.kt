package com.eliteprime.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun ArenaCleanMobileTopBar(
    onToggleOrientation: () -> Unit,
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

        // Orientation Toggle Action
        IconButton(onClick = onToggleOrientation, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Default.ScreenRotation, "Orientation", tint = Color(0xFF00E5FF))
        }
    }
}
