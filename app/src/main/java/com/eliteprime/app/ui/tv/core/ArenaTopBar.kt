package com.eliteprime.app.ui.tv.core

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import com.eliteprime.app.R
import com.eliteprime.app.ui.components.ArenaLiveLogo

enum class TvNavTab {
    HOME,
    LIVE,
    RADAR,
    CATCH_UP,
    MOVIES,
    SERIES,
    FAVORITES,
    SEARCH
}

private object NeonNavTheme {
    val TopBarFrosted = Color(0xF00B0E14)       // Scrolled Frosted Dark Glass
    val NeonCyan = Color(0xFF00E5FF)             // Sharp Core Neon Cyan
    val NeonGlow = Color(0x6600E5FF)             // Diffused Outer Glow
    val TextUnselected = Color(0xFF8E95A5)       // Muted Unfocused Gray
    val TextSelected = Color(0xFFFFFFFF)         // High Contrast White
}

@Composable
fun ArenaTopBar(
    activeTab: TvNavTab,
    isScrolled: Boolean,
    onTabSelected: (TvNavTab) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    topBarFocusRequester: FocusRequester? = null
) {
    val backgroundColor = if (isScrolled) NeonNavTheme.TopBarFrosted else Color.Transparent

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp),
        color = backgroundColor,
        shape = RoundedCornerShape(20.dp),
        tonalElevation = if (isScrolled) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: "ARENA LIVE" Logo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArenaLiveLogo(modifier = Modifier.height(32.dp))
            }

            // Center: Minimal Horizontal Navigation Tabs with Neon Underline (Zero Container Fills)
            Row(
                modifier = Modifier.focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvNavTabItem(
                    title = stringResource(R.string.nav_home),
                    isSelected = activeTab == TvNavTab.HOME,
                    onSelect = { onTabSelected(TvNavTab.HOME) },
                    focusRequester = if (activeTab == TvNavTab.HOME) topBarFocusRequester else null
                )
                TvNavTabItem(
                    title = stringResource(R.string.nav_live_tv),
                    isSelected = activeTab == TvNavTab.LIVE,
                    onSelect = { onTabSelected(TvNavTab.LIVE) }
                )
                TvNavTabItem(
                    title = stringResource(R.string.nav_radar),
                    isSelected = activeTab == TvNavTab.RADAR,
                    onSelect = { onTabSelected(TvNavTab.RADAR) },
                    focusRequester = if (activeTab == TvNavTab.RADAR) topBarFocusRequester else null
                )
                TvNavTabItem(
                    title = stringResource(R.string.nav_catch_up),
                    isSelected = activeTab == TvNavTab.CATCH_UP,
                    onSelect = { onTabSelected(TvNavTab.CATCH_UP) },
                    focusRequester = if (activeTab == TvNavTab.CATCH_UP) topBarFocusRequester else null
                )
                TvNavTabItem(
                    title = stringResource(R.string.nav_movies),
                    isSelected = activeTab == TvNavTab.MOVIES,
                    onSelect = { onTabSelected(TvNavTab.MOVIES) },
                    focusRequester = if (activeTab == TvNavTab.MOVIES) topBarFocusRequester else null
                )
                TvNavTabItem(
                    title = stringResource(R.string.nav_series),
                    isSelected = activeTab == TvNavTab.SERIES,
                    onSelect = { onTabSelected(TvNavTab.SERIES) },
                    focusRequester = if (activeTab == TvNavTab.SERIES) topBarFocusRequester else null
                )
                TvNavTabItem(
                    title = stringResource(R.string.my_area_favorites),
                    isSelected = activeTab == TvNavTab.FAVORITES,
                    onSelect = { onTabSelected(TvNavTab.FAVORITES) }
                )
                TvNavTabItem(
                    title = stringResource(R.string.nav_search),
                    isSelected = activeTab == TvNavTab.SEARCH,
                    onSelect = { onTabSelected(TvNavTab.SEARCH) }
                )
            }

            // Right: Settings / Profile Icon (Lights up Neon Cyan on focus)
            ArenaTopBarIconButton(
                icon = Icons.Default.Settings,
                contentDescription = stringResource(R.string.nav_settings),
                onClick = onNavigateToSettings
            )
        }
    }
}

@Composable
fun TvNavTabItem(
    title: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    val indicatorWidth by animateDpAsState(
        targetValue = if (isSelected || isFocused) 36.dp else 0.dp,
        animationSpec = tween(250),
        label = "neonUnderlineAnim"
    )

    val finalModifier = modifier
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .onFocusChanged { isFocused = it.isFocused }
        .clickable { onSelect() }
        .padding(horizontal = 10.dp, vertical = 6.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = finalModifier
    ) {
        Text(
            text = title,
            color = when {
                isFocused -> NeonNavTheme.NeonCyan
                isSelected -> NeonNavTheme.TextSelected
                else -> NeonNavTheme.TextUnselected
            },
            fontSize = 14.sp,
            fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Neon Glow Underline Indicator Line
        Box(
            modifier = Modifier
                .height(3.dp)
                .width(indicatorWidth)
                .drawBehind {
                    if (isSelected || isFocused) {
                        // Outer diffused neon glow
                        drawRoundRect(
                            color = Color(0x6600E5FF),
                            size = Size(size.width + 12.dp.toPx(), size.height + 6.dp.toPx()),
                            topLeft = Offset(-6.dp.toPx(), -3.dp.toPx()),
                            cornerRadius = CornerRadius(6.dp.toPx())
                        )
                        // Inner sharp core neon line
                        drawRoundRect(
                            color = Color(0xFF00E5FF),
                            cornerRadius = CornerRadius(2.dp.toPx())
                        )
                    }
                }
        )
    }
}

@Composable
fun ArenaTopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .size(36.dp),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) NeonNavTheme.NeonCyan else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = NeonNavTheme.NeonCyan
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isFocused) Color.Black else NeonNavTheme.TextSelected,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
