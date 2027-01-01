package com.eliteprime.app.ui.tv.core

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.delay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import com.eliteprime.app.R
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.ui.components.MeemLogoVariant
import com.eliteprime.app.ui.theme.AppColors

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

private data class RailDestination(
    val tab: TvNavTab,
    val labelRes: Int,
    val icon: ImageVector
)

private val PrimaryRailDestinations = listOf(
    RailDestination(TvNavTab.HOME, R.string.nav_home, Icons.Default.Home),
    RailDestination(TvNavTab.LIVE, R.string.nav_live_tv, Icons.Default.LiveTv),
    RailDestination(TvNavTab.RADAR, R.string.nav_radar, Icons.Default.Radar),
    RailDestination(TvNavTab.CATCH_UP, R.string.nav_catch_up, Icons.Default.History),
    RailDestination(TvNavTab.MOVIES, R.string.nav_movies, Icons.Default.Movie),
    RailDestination(TvNavTab.SERIES, R.string.nav_series, Icons.Default.VideoLibrary),
    RailDestination(TvNavTab.FAVORITES, R.string.my_area_favorites, Icons.Default.Favorite)
)

/**
 * Collapsible, D-pad scrollable floating glass left rail scaffold for Android TV screens.
 * - Starts strictly collapsed (64.dp) while focus is on screen content.
 * - Expands to 220.dp only when the user navigates D-pad focus into the rail.
 * - Uses LazyColumn so all 9 navigation & utility entries scroll smoothly on any TV screen height.
 */
@Composable
fun MeemTvRailScaffold(
    activeTab: TvNavTab,
    onTabSelected: (TvNavTab) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    topBarFocusRequester: FocusRequester? = null,
    onKidsTopBarMoveDown: (() -> Unit)? = null,
    showTopEndBrandWatermark: Boolean = (
        activeTab == TvNavTab.HOME ||
            activeTab == TvNavTab.MOVIES ||
            activeTab == TvNavTab.SERIES
        ),
    isContentScrolled: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val activeProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current
    if (activeProfile.isKids) {
        val openProfiles = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current
        val kidsTab = when (activeTab) {
            TvNavTab.LIVE -> com.eliteprime.app.ui.components.KidsNavTab.LIVE
            TvNavTab.FAVORITES -> com.eliteprime.app.ui.components.KidsNavTab.FAVORITES
            TvNavTab.SEARCH -> com.eliteprime.app.ui.components.KidsNavTab.SEARCH
            else -> com.eliteprime.app.ui.components.KidsNavTab.HOME
        }
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(AppColors.Canvas)
        ) {
            com.eliteprime.app.ui.components.KidsOnlyTopNavbar(
                profile = activeProfile,
                activeTab = kidsTab,
                isTv = true,
                topBarFocusRequester = topBarFocusRequester,
                onMoveDown = onKidsTopBarMoveDown,
                onSelectTab = { selected ->
                    when (selected) {
                        com.eliteprime.app.ui.components.KidsNavTab.HOME -> onTabSelected(TvNavTab.HOME)
                        com.eliteprime.app.ui.components.KidsNavTab.LIVE -> onTabSelected(TvNavTab.LIVE)
                        com.eliteprime.app.ui.components.KidsNavTab.FAVORITES -> onTabSelected(TvNavTab.FAVORITES)
                        com.eliteprime.app.ui.components.KidsNavTab.SEARCH -> onTabSelected(TvNavTab.SEARCH)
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

    val isProfilePickerActive = com.eliteprime.app.ui.theme.LocalProfilePickerActive.current
    val isIntroActive = com.eliteprime.app.ui.components.LocalOpeningIntroActive.current
    val isOverlayBlockingFocus = isProfilePickerActive || isIntroActive

    var railHasFocus by remember { mutableStateOf(false) }
    var railCanAcceptFocus by remember { mutableStateOf(false) }
    val railListState = rememberLazyListState()

    // Prevent Android TV's automatic focus assignment from landing on the left rail when
    // entering a screen, dismissing the intro, or selecting/switching a profile.
    LaunchedEffect(isOverlayBlockingFocus, activeProfile.id) {
        railCanAcceptFocus = false
        if (isOverlayBlockingFocus) {
            railHasFocus = false
        } else {
            delay(320)
            railCanAcceptFocus = true
        }
    }
    val effectiveRailCanFocus = railCanAcceptFocus && !isOverlayBlockingFocus

    val railWidth by animateDpAsState(
        targetValue = if (railHasFocus) 220.dp else 64.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tvRailWidth"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
    ) {
        // Main screen content reserved beside collapsed rail width (no layout shift on expand)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 82.dp),
            content = content
        )

        // Borderless Top-End brand mark on hero stage: fades out on scroll down or when rail opens
        AnimatedVisibility(
            visible = showTopEndBrandWatermark && !railHasFocus && !isContentScrolled,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(6f)
                .padding(top = 24.dp, end = 34.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                AppColors.Canvas.copy(alpha = 0.52f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                MeemLogo(
                    height = 28.dp,
                    maxWidth = 148.dp,
                    variant = MeemLogoVariant.WORDMARK,
                    modifier = Modifier.alpha(0.90f)
                )
            }
        }

        // Soft backdrop scrim behind expanded drawer for crisp visual separation (RTL-aware)
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val scrimColors = listOf(
            AppColors.Canvas.copy(alpha = 0.84f),
            AppColors.Canvas.copy(alpha = 0.40f),
            Color.Transparent
        )
        AnimatedVisibility(
            visible = railHasFocus,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(8f)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(380.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                colors = if (isRtl) scrimColors.reversed() else scrimColors
                            )
                        )
                )
            }
        }

        // Floating glass collapsible left rail
        val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .zIndex(12f)
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp)
                .width(railWidth)
                .fillMaxHeight()
                .focusProperties {
                    canFocus = effectiveRailCanFocus
                    if (!effectiveRailCanFocus) {
                        onEnter = { cancelFocusChange() }
                    }
                }
                .onFocusChanged { railHasFocus = it.hasFocus && effectiveRailCanFocus }
                .focusGroup(),
            shape = brandStyle.railShape,
            color = AppColors.CanvasElevated.copy(alpha = if (railHasFocus) 0.96f else 0.90f),
            border = BorderStroke(
                width = if (railHasFocus) brandStyle.focusedBorderWidthDp * 0.75f else brandStyle.borderWidthDp,
                color = if (railHasFocus) AppColors.Brand.copy(alpha = 0.65f) else AppColors.Outline
            ),
            tonalElevation = if (railHasFocus) 16.dp else 6.dp,
            shadowElevation = if (railHasFocus) 18.dp else 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = if (railHasFocus) Alignment.Start else Alignment.CenterHorizontally
            ) {
                // Brand wordmark header appears cleanly only when the left rail is expanded
                AnimatedVisibility(
                    visible = railHasFocus,
                    enter = fadeIn(tween(180)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(150))
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            MeemLogo(
                                height = 30.dp,
                                maxWidth = 156.dp,
                                variant = MeemLogoVariant.WORDMARK
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                val activeProfileInRail = com.eliteprime.app.ui.theme.LocalActiveProfile.current
                val visibleRailDestinations = remember(activeProfileInRail.isKids) {
                    if (activeProfileInRail.isKids) {
                        PrimaryRailDestinations.filter {
                            it.tab != TvNavTab.RADAR && it.tab != TvNavTab.CATCH_UP
                        }
                    } else {
                        PrimaryRailDestinations
                    }
                }

                // Scrollable LazyColumn containing all primary tabs + divider + footer utilities
                LazyColumn(
                    state = railListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = if (railHasFocus) Alignment.Start else Alignment.CenterHorizontally,
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(
                        items = visibleRailDestinations,
                        key = { it.tab.name },
                        contentType = { "rail_nav_item" }
                    ) { dest ->
                        val isSelected = activeTab == dest.tab
                        MeemTvRailItem(
                            label = stringResource(dest.labelRes),
                            icon = dest.icon,
                            isSelected = isSelected,
                            expanded = railHasFocus,
                            canFocus = effectiveRailCanFocus,
                            focusRequester = if (isSelected) topBarFocusRequester else null,
                            onClick = { onTabSelected(dest.tab) }
                        )
                    }

                    item(key = "rail_divider", contentType = "rail_divider") {
                        HorizontalDivider(
                            color = AppColors.Divider,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    item(key = "rail_search", contentType = "rail_nav_item") {
                        MeemTvRailItem(
                            label = stringResource(R.string.nav_search),
                            icon = Icons.Default.Search,
                            isSelected = activeTab == TvNavTab.SEARCH,
                            expanded = railHasFocus,
                            canFocus = effectiveRailCanFocus,
                            focusRequester = if (activeTab == TvNavTab.SEARCH) topBarFocusRequester else null,
                            onClick = { onTabSelected(TvNavTab.SEARCH) }
                        )
                    }

                    item(key = "rail_profile", contentType = "rail_nav_item") {
                        val openProfiles = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current
                        MeemTvRailItem(
                            label = activeProfile.name,
                            icon = com.eliteprime.app.ui.screens.profiles.profileAvatarIcon(activeProfile.avatarKey),
                            isSelected = false,
                            expanded = railHasFocus,
                            canFocus = effectiveRailCanFocus,
                            onClick = openProfiles,
                            leadingContent = {
                                com.eliteprime.app.ui.screens.profiles.ProfileAvatarBadge(
                                    profile = activeProfile,
                                    size = 24.dp
                                )
                            }
                        )
                    }

                    item(key = "rail_settings", contentType = "rail_nav_item") {
                        MeemTvRailItem(
                            label = stringResource(R.string.nav_settings),
                            icon = Icons.Default.Settings,
                            isSelected = false,
                            expanded = railHasFocus,
                            canFocus = effectiveRailCanFocus,
                            onClick = onNavigateToSettings
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MeemTvRailItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    canFocus: Boolean = true,
    focusRequester: FocusRequester? = null,
    leadingContent: (@Composable () -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "railItemScale"
    )
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val shape = brandStyle.navItemShape
    val containerColor = when {
        isFocused -> AppColors.Brand
        isSelected -> AppColors.BrandMuted
        else -> Color.Transparent
    }
    val borderColor = when {
        isFocused -> AppColors.Focus
        isSelected -> AppColors.Brand.copy(alpha = 0.55f)
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .focusProperties { this.canFocus = canFocus }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (expanded) Modifier.fillMaxWidth() else Modifier.width(44.dp))
            .height(38.dp)
            .clip(shape)
            .background(containerColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        color = borderColor,
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (expanded) 12.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center
        ) {
            if (leadingContent != null) {
                leadingContent()
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = when {
                        isFocused -> AppColors.Canvas
                        isSelected -> AppColors.Brand
                        else -> AppColors.TextSecondary
                    },
                    modifier = Modifier.size(19.dp)
                )
            }
            if (expanded) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = label,
                    color = when {
                        isFocused -> AppColors.Canvas
                        isSelected -> AppColors.TextPrimary
                        else -> AppColors.TextSecondary
                    },
                    fontSize = 13.sp,
                    fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected && !isFocused) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(AppColors.Brand)
                    )
                }
            }
        }
    }
}

/**
 * Legacy-compatible horizontal pill bar for secondary TV screens that embed a bar inline.
 * Refactored to unified rounded glass pills without neon underlines.
 */
@Composable
fun MeemTopBar(
    activeTab: TvNavTab,
    isScrolled: Boolean,
    onTabSelected: (TvNavTab) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    topBarFocusRequester: FocusRequester? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp),
        color = AppColors.CanvasElevated.copy(alpha = if (isScrolled) 0.94f else 0.72f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, AppColors.Outline),
        tonalElevation = if (isScrolled) 8.dp else 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MeemLogo(
                height = 30.dp,
                maxWidth = 150.dp,
                variant = MeemLogoVariant.WORDMARK
            )

            Row(
                modifier = Modifier.focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrimaryRailDestinations.forEach { dest ->
                    TvNavTabItem(
                        title = stringResource(dest.labelRes),
                        isSelected = activeTab == dest.tab,
                        onSelect = { onTabSelected(dest.tab) },
                        focusRequester = if (activeTab == dest.tab) topBarFocusRequester else null
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MeemTopBarIconButton(
                    icon = Icons.Default.Search,
                    contentDescription = stringResource(R.string.nav_search),
                    onClick = { onTabSelected(TvNavTab.SEARCH) }
                )
                MeemTopBarIconButton(
                    icon = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.nav_settings),
                    onClick = onNavigateToSettings
                )
                com.eliteprime.app.ui.screens.profiles.ProfileAvatarChip(
                    profile = com.eliteprime.app.ui.theme.LocalActiveProfile.current,
                    onClick = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current
                )
            }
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

    Box(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    isFocused -> AppColors.Brand
                    isSelected -> AppColors.BrandMuted
                    else -> Color.Transparent
                }
            )
            .border(
                width = 1.dp,
                color = when {
                    isFocused -> AppColors.Focus
                    isSelected -> AppColors.Brand.copy(alpha = 0.5f)
                    else -> Color.Transparent
                },
                shape = RoundedCornerShape(16.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onSelect() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = when {
                isFocused -> AppColors.Canvas
                isSelected -> AppColors.TextPrimary
                else -> AppColors.TextSecondary
            },
            fontSize = 13.sp,
            fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun MeemTopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .size(38.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, AppColors.Outline)),
            focusedBorder = Border(BorderStroke(1.5.dp, AppColors.Focus))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
