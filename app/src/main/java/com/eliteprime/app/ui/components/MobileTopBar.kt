package com.eliteprime.app.ui.components

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eliteprime.app.R

enum class MobileNavTab {
    HOME,
    LIVE,
    RADAR,
    CATCH_UP,
    MOVIES,
    SERIES,
    MY_AREA,
    SEARCH;

    companion object {
        @Deprecated("Use MY_AREA instead", ReplaceWith("MY_AREA"))
        val FAVORITES = MY_AREA
    }
}

private object MobileNavTheme {
    val TopBarFrosted = Color(0xF00B0E14)
    val NeonCyan = Color(0xFF00E5FF)
    val TextUnselected = Color(0xFF8E95A5)
    val TextSelected = Color(0xFFFFFFFF)
}

@Composable
fun MobileTopBar(
    activeTab: MobileNavTab? = null,
    isScrolled: Boolean,
    onTabSelected: (MobileNavTab) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onSyncClick: () -> Unit = {},
    isSyncing: Boolean = false
) {
    val backgroundColor = if (isScrolled) MobileNavTheme.TopBarFrosted else Color.Transparent

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        color = backgroundColor,
        tonalElevation = if (isScrolled) 4.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Logo
            ArenaLiveLogo(modifier = Modifier.height(26.dp))

            val configuration = LocalConfiguration.current
            val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

            if (!isPortrait) {
                Spacer(modifier = Modifier.width(12.dp))
                // Center: Scrollable Horizontal Navigation Tabs
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        MobileNavTabItem(
                            title = stringResource(R.string.nav_home),
                            isSelected = activeTab == MobileNavTab.HOME,
                            onSelect = { onTabSelected(MobileNavTab.HOME) }
                        )
                    }
                    item {
                        MobileNavTabItem(
                            title = stringResource(R.string.nav_live_tv),
                            isSelected = activeTab == MobileNavTab.LIVE,
                            onSelect = { onTabSelected(MobileNavTab.LIVE) }
                        )
                    }
                    item {
                        MobileNavTabItem(
                            title = stringResource(R.string.nav_radar),
                            isSelected = activeTab == MobileNavTab.RADAR,
                            onSelect = { onTabSelected(MobileNavTab.RADAR) }
                        )
                    }
                    item {
                        MobileNavTabItem(
                            title = stringResource(R.string.nav_catch_up),
                            isSelected = activeTab == MobileNavTab.CATCH_UP,
                            onSelect = { onTabSelected(MobileNavTab.CATCH_UP) }
                        )
                    }
                    item {
                        MobileNavTabItem(
                            title = stringResource(R.string.nav_movies),
                            isSelected = activeTab == MobileNavTab.MOVIES,
                            onSelect = { onTabSelected(MobileNavTab.MOVIES) }
                        )
                    }
                    item {
                        MobileNavTabItem(
                            title = stringResource(R.string.nav_series),
                            isSelected = activeTab == MobileNavTab.SERIES,
                            onSelect = { onTabSelected(MobileNavTab.SERIES) }
                        )
                    }
                    item {
                        MobileNavTabItem(
                            title = stringResource(R.string.nav_my_area),
                            isSelected = activeTab == MobileNavTab.MY_AREA,
                            onSelect = { onTabSelected(MobileNavTab.MY_AREA) }
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            // Right: Actions (Orientation Toggle, Search & Settings)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val context = LocalContext.current
                val activity = context as? Activity
                val configuration = LocalConfiguration.current
                val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

                IconButton(
                    onClick = {
                        val targetOrientation = if (isPortrait) "LANDSCAPE" else "PORTRAIT"
                        activity?.requestedOrientation = if (isPortrait) {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                        }
                        context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
                            .edit()
                            .putString("preferred_orientation", targetOrientation)
                            .apply()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isPortrait) Icons.Default.ScreenRotation else Icons.Default.StayCurrentPortrait,
                        contentDescription = "Toggle Orientation",
                        tint = MobileNavTheme.NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Sync button with smooth spin animation when syncing
                val infiniteTransition = rememberInfiniteTransition(label = "sync")
                val syncRotation by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "syncRotation"
                )

                IconButton(
                    onClick = onSyncClick,
                    enabled = !isSyncing,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Sync",
                        tint = if (isSyncing) MobileNavTheme.NeonCyan else MobileNavTheme.TextSelected,
                        modifier = Modifier
                            .size(18.dp)
                            .then(if (isSyncing) Modifier.rotate(syncRotation) else Modifier)
                    )
                }

                IconButton(
                    onClick = onNavigateToSearch,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MobileNavTheme.TextSelected,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onNavigateToSettings,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = MobileNavTheme.TextSelected,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileNavTabItem(
    title: String,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val indicatorWidth by animateDpAsState(
        targetValue = if (isSelected) 28.dp else 0.dp,
        animationSpec = tween(200),
        label = "mobileUnderlineAnim"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable { onSelect() }
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = title,
            color = if (isSelected) MobileNavTheme.NeonCyan else MobileNavTheme.TextUnselected,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(3.dp))

        // Neon Underline Indicator
        Box(
            modifier = Modifier
                .height(2.5.dp)
                .width(indicatorWidth)
                .drawBehind {
                    if (isSelected) {
                        drawRoundRect(
                            color = Color(0x6600E5FF),
                            size = Size(size.width + 8.dp.toPx(), size.height + 4.dp.toPx()),
                            topLeft = Offset(-4.dp.toPx(), -2.dp.toPx()),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                        drawRoundRect(
                            color = Color(0xFF00E5FF),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }
                }
        )
    }
}
