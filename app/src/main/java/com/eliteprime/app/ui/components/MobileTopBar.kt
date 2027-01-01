package com.eliteprime.app.ui.components

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StayCurrentPortrait
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.AppColors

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

private data class MobileRailDestination(
    val tab: MobileNavTab,
    val labelRes: Int,
    val icon: ImageVector
)

private val MobilePrimaryDestinations = listOf(
    MobileRailDestination(MobileNavTab.HOME, R.string.nav_home, Icons.Default.Home),
    MobileRailDestination(MobileNavTab.LIVE, R.string.nav_live_tv, Icons.Default.LiveTv),
    MobileRailDestination(MobileNavTab.RADAR, R.string.nav_radar, Icons.Default.Radar),
    MobileRailDestination(MobileNavTab.CATCH_UP, R.string.nav_catch_up, Icons.Default.History),
    MobileRailDestination(MobileNavTab.MOVIES, R.string.nav_movies, Icons.Default.Movie),
    MobileRailDestination(MobileNavTab.SERIES, R.string.nav_series, Icons.Default.VideoLibrary),
    MobileRailDestination(MobileNavTab.MY_AREA, R.string.nav_my_area, Icons.Default.Favorite)
)

/**
 * Collapsible floating glass left rail for Mobile Landscape & Tablet screens.
 * In Portrait, content renders full-width seamlessly with AppNavigation's bottom bar.
 * Moves utility actions (Search, Sync, Orientation, Settings) into a clean rail footer.
 */
@Composable
fun MeemMobileRailScaffold(
    activeTab: MobileNavTab?,
    onTabSelected: (MobileNavTab) -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onSyncClick: () -> Unit = {},
    isSyncing: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    if (isPortrait) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(AppColors.Canvas),
            content = content
        )
        return
    }

    val activeProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current
    if (activeProfile.isKids) {
        val openProfiles = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current
        val kidsTab = when (activeTab) {
            MobileNavTab.LIVE -> KidsNavTab.LIVE
            MobileNavTab.MY_AREA -> KidsNavTab.FAVORITES
            MobileNavTab.SEARCH -> KidsNavTab.SEARCH
            else -> KidsNavTab.HOME
        }
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(AppColors.Canvas)
        ) {
            KidsOnlyTopNavbar(
                profile = activeProfile,
                activeTab = kidsTab,
                isTv = false,
                onSelectTab = { selected ->
                    when (selected) {
                        KidsNavTab.HOME -> onTabSelected(MobileNavTab.HOME)
                        KidsNavTab.LIVE -> onTabSelected(MobileNavTab.LIVE)
                        KidsNavTab.FAVORITES -> onTabSelected(MobileNavTab.MY_AREA)
                        KidsNavTab.SEARCH -> onNavigateToSearch()
                    }
                },
                onSwitchProfile = openProfiles
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                content = content
            )
        }
        return
    }

    val context = LocalContext.current
    val activity = context as? Activity
    var isExpanded by remember { mutableStateOf(false) }

    val railWidth by animateDpAsState(
        targetValue = if (isExpanded) 206.dp else 60.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "mobileRailWidth"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "mobileRailSync")
    val syncRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mobileRailSyncRot"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
    ) {
        // Content sits cleanly beside collapsed floating rail
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 74.dp),
            content = content
        )

        // Tap-outside scrim when drawer is expanded
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(8f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppColors.Canvas.copy(alpha = 0.65f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { isExpanded = false }
            )
        }

        // Floating glass collapsible left rail
        val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .zIndex(12f)
                .padding(start = 10.dp, top = 10.dp, bottom = 10.dp)
                .width(railWidth)
                .fillMaxHeight(),
            shape = brandStyle.railShape,
            color = AppColors.CanvasElevated.copy(alpha = if (isExpanded) 0.97f else 0.90f),
            border = BorderStroke(
                brandStyle.borderWidthDp,
                if (isExpanded) AppColors.Brand.copy(alpha = 0.50f) else AppColors.Outline
            ),
            shadowElevation = if (isExpanded) 16.dp else 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 7.dp, vertical = 10.dp),
                horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
            ) {
                // Header: expand/collapse toggle + brand logo when expanded
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .padding(horizontal = if (isExpanded) 6.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (isExpanded) Arrangement.SpaceBetween else Arrangement.Center
                ) {
                    if (isExpanded) {
                        MeemLogo(
                            height = 26.dp,
                            maxWidth = 128.dp
                        )
                    }
                    Surface(
                        onClick = { isExpanded = !isExpanded },
                        shape = brandStyle.navItemShape,
                        color = if (isExpanded) AppColors.Surface else AppColors.Brand,
                        border = BorderStroke(
                            width = 1.5.dp,
                            color = if (isExpanded) AppColors.Brand.copy(alpha = 0.65f) else AppColors.Focus
                        ),
                        shadowElevation = if (isExpanded) 0.dp else 6.dp,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.Close else Icons.Default.Menu,
                                contentDescription = if (isExpanded) "Collapse menu" else "Expand menu",
                                tint = if (isExpanded) AppColors.Brand else AppColors.Canvas,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Primary navigation list (scrollable on short landscape screens)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    MobilePrimaryDestinations.forEach { dest ->
                        val isSelected = activeTab == dest.tab
                        MobileRailItem(
                            label = stringResource(dest.labelRes),
                            icon = dest.icon,
                            isSelected = isSelected,
                            expanded = isExpanded,
                            onClick = {
                                isExpanded = false
                                onTabSelected(dest.tab)
                            }
                        )
                    }
                }

                // Clean rail footer for utility actions (Search, Sync, Orientation, Settings)
                HorizontalDivider(
                    color = AppColors.Divider,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = if (isExpanded) Alignment.Start else Alignment.CenterHorizontally
                ) {
                    MobileRailItem(
                        label = stringResource(R.string.nav_search),
                        icon = Icons.Default.Search,
                        isSelected = activeTab == MobileNavTab.SEARCH,
                        expanded = isExpanded,
                        onClick = {
                            isExpanded = false
                            onNavigateToSearch()
                        }
                    )
                    MobileRailItem(
                        label = "Sync",
                        icon = Icons.Default.Sync,
                        isSelected = isSyncing,
                        expanded = isExpanded,
                        iconModifier = if (isSyncing) Modifier.rotate(syncRotation) else Modifier,
                        onClick = {
                            if (!isSyncing) onSyncClick()
                        }
                    )
                    MobileRailItem(
                        label = "Portrait",
                        icon = Icons.Default.StayCurrentPortrait,
                        isSelected = false,
                        expanded = isExpanded,
                        tintOverride = AppColors.Brand,
                        onClick = {
                            isExpanded = false
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
                                .edit()
                                .putString("preferred_orientation", "PORTRAIT")
                                .apply()
                        }
                    )
                    MobileRailItem(
                        label = stringResource(R.string.nav_settings),
                        icon = Icons.Default.Settings,
                        isSelected = false,
                        expanded = isExpanded,
                        onClick = {
                            isExpanded = false
                            onNavigateToSettings()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileRailItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    iconModifier: Modifier = Modifier,
    tintOverride: Color? = null
) {
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Surface(
        onClick = onClick,
        modifier = Modifier
            .then(if (expanded) Modifier.fillMaxWidth() else Modifier.size(40.dp))
            .height(38.dp),
        shape = brandStyle.navItemShape,
        color = if (isSelected) AppColors.BrandMuted else Color.Transparent,
        border = if (isSelected) BorderStroke(brandStyle.borderWidthDp, AppColors.Brand.copy(alpha = 0.55f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (expanded) 10.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tintOverride ?: if (isSelected) AppColors.Brand else AppColors.TextSecondary,
                modifier = iconModifier.size(18.dp)
            )
            if (expanded) {
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = label,
                    color = if (isSelected) AppColors.TextPrimary else AppColors.TextSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(AppColors.Brand)
                    )
                }
            }
        }
    }
}

/**
 * Legacy-compatible inline top bar for secondary landscape screens (Live TV, My Area, Continue Watching).
 * Refactored to smooth 16dp rounded glass pills without neon underlines.
 */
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
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(18.dp),
        color = AppColors.CanvasElevated.copy(alpha = if (isScrolled) 0.94f else 0.78f),
        border = BorderStroke(1.dp, AppColors.Outline),
        tonalElevation = if (isScrolled) 6.dp else 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MeemLogo(
                height = 28.dp,
                maxWidth = 132.dp
            )

            val configuration = LocalConfiguration.current
            val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

            if (!isPortrait) {
                Spacer(modifier = Modifier.width(10.dp))
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(MobilePrimaryDestinations.size) { index ->
                        val dest = MobilePrimaryDestinations[index]
                        MobileNavTabItem(
                            title = stringResource(dest.labelRes),
                            isSelected = activeTab == dest.tab,
                            onSelect = { onTabSelected(dest.tab) }
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val context = LocalContext.current
                val activity = context as? Activity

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
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (isPortrait) Icons.Default.ScreenRotation else Icons.Default.StayCurrentPortrait,
                        contentDescription = "Toggle Orientation",
                        tint = AppColors.Brand,
                        modifier = Modifier.size(18.dp)
                    )
                }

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
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Sync",
                        tint = if (isSyncing) AppColors.Brand else AppColors.TextPrimary,
                        modifier = Modifier
                            .size(18.dp)
                            .then(if (isSyncing) Modifier.rotate(syncRotation) else Modifier)
                    )
                }

                IconButton(
                    onClick = onNavigateToSearch,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onNavigateToSettings,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = AppColors.TextPrimary,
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
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (isSelected) AppColors.BrandMuted else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (isSelected) AppColors.Brand.copy(alpha = 0.55f) else Color.Transparent,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onSelect() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (isSelected) AppColors.TextPrimary else AppColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
