package com.eliteprime.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.domain.model.UserProfile
import com.eliteprime.app.ui.screens.dashboard.DashboardUiState
import com.eliteprime.app.ui.screens.profiles.ProfileAvatarBadge
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes
import kotlinx.coroutines.launch

enum class KidsNavTab {
    HOME,
    LIVE,
    FAVORITES,
    SEARCH
}

/**
 * Custom, joyful, ultra-simple Top Navbar built exclusively for Kids Profiles (TV & Tablet/Landscape).
 *
 * Keeps only what a child needs right at the top with full, never-truncated labels:
 * - Left: Kids avatar + friendly greeting + KIDS star pill
 * - Center: 3 huge colorful pill tabs (Home, Favorites, Search) — Movies, Series & Live TV
 *   are all presented directly as horizontal rows on Home so kids never get lost in menus
 * - Right: 1-click Switch Profile button for parents
 */
@Composable
fun KidsOnlyTopNavbar(
    profile: UserProfile,
    activeTab: KidsNavTab,
    isTv: Boolean,
    onSelectTab: (KidsNavTab) -> Unit,
    onSwitchProfile: () -> Unit,
    modifier: Modifier = Modifier,
    topBarFocusRequester: FocusRequester? = null,
    onMoveDown: (() -> Unit)? = null
) {
    val palette = LocalBrandPalette.current
    val horizontalPad = if (isTv) 28.dp else 12.dp
    val favoritesLabel = stringResource(R.string.nav_favorites).removePrefix("★").trim()

    Surface(
        shape = RoundedCornerShape(if (isTv) 20.dp else 16.dp),
        color = palette.surface.copy(alpha = 0.96f),
        border = BorderStroke(1.2.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad, vertical = if (isTv) 10.dp else 6.dp)
            .then(
                if (isTv && onMoveDown != null) {
                    Modifier.onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                            onMoveDown()
                            true
                        } else {
                            false
                        }
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFF59E0B).copy(alpha = 0.14f),
                            Color(0xFF38BDF8).copy(alpha = 0.08f),
                            Color(0xFFEC4899).copy(alpha = 0.08f)
                        )
                    )
                )
                .padding(horizontal = if (isTv) 16.dp else 10.dp, vertical = if (isTv) 8.dp else 6.dp)
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 10.dp)
        ) {
            // Left: Kids Profile Identity
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 8.dp else 6.dp)
            ) {
                ProfileAvatarBadge(
                    profile = profile,
                    size = if (isTv) 34.dp else 30.dp
                )
                Text(
                    text = profile.name,
                    color = palette.textPrimary,
                    fontSize = if (isTv) 15.sp else 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = if (isTv) 96.dp else 72.dp)
                )
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFF59E0B)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = stringResource(R.string.profiles_kids_badge),
                            color = Color.Black,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Center: 4 Clean Balanced Navigation Pills (Home, Live TV, Favorites, Search)
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = if (isTv) Modifier else Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 8.dp)
                ) {
                    KidsNavbarPill(
                        label = stringResource(R.string.nav_home),
                        icon = Icons.Rounded.Home,
                        accentColor = Color(0xFF0EA5E9),
                        isSelected = activeTab == KidsNavTab.HOME,
                        isTv = isTv,
                        focusRequester = if (activeTab == KidsNavTab.HOME) topBarFocusRequester else null,
                        onClick = { onSelectTab(KidsNavTab.HOME) }
                    )
                    KidsNavbarPill(
                        label = stringResource(R.string.nav_live_tv),
                        icon = Icons.Rounded.LiveTv,
                        accentColor = Color(0xFF10B981),
                        isSelected = activeTab == KidsNavTab.LIVE,
                        isTv = isTv,
                        focusRequester = if (activeTab == KidsNavTab.LIVE) topBarFocusRequester else null,
                        onClick = { onSelectTab(KidsNavTab.LIVE) }
                    )
                    KidsNavbarPill(
                        label = favoritesLabel,
                        icon = Icons.Rounded.Favorite,
                        accentColor = Color(0xFFEC4899),
                        isSelected = activeTab == KidsNavTab.FAVORITES,
                        isTv = isTv,
                        focusRequester = if (activeTab == KidsNavTab.FAVORITES) topBarFocusRequester else null,
                        onClick = { onSelectTab(KidsNavTab.FAVORITES) }
                    )
                    KidsNavbarPill(
                        label = stringResource(R.string.nav_search),
                        icon = Icons.Rounded.Search,
                        accentColor = Color(0xFF8B5CF6),
                        isSelected = activeTab == KidsNavTab.SEARCH,
                        isTv = isTv,
                        focusRequester = if (activeTab == KidsNavTab.SEARCH) topBarFocusRequester else null,
                        onClick = { onSelectTab(KidsNavTab.SEARCH) }
                    )
                }
            }

            // Right: 1-Click Switch Profile (for parents)
            KidsNavbarPill(
                label = stringResource(R.string.profiles_switch_title),
                icon = Icons.Rounded.SwapHoriz,
                accentColor = Color(0xFFF59E0B),
                isSelected = false,
                isTv = isTv,
                onClick = onSwitchProfile
            )
        }
    }
}

@Composable
private fun KidsNavbarPill(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    isSelected: Boolean,
    isTv: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "kidsNavPillScale"
    )
    val pillShape = CircleShape
    val containerColor = when {
        isFocused -> accentColor
        isSelected -> accentColor.copy(alpha = 0.24f)
        else -> palette.surfaceElevated.copy(alpha = 0.72f)
    }
    val contentColor = when {
        isFocused -> Color.White
        isSelected -> Color.White
        else -> palette.textPrimary
    }
    val borderColor = when {
        isFocused -> Color.White
        isSelected -> accentColor
        else -> palette.divider
    }

    Box(
        modifier = Modifier
            .wrapContentWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(pillShape)
            .background(containerColor)
            .border(
                width = if (isFocused) 2.dp else if (isSelected) 1.5.dp else 1.dp,
                color = borderColor,
                shape = pillShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (isTv) 13.dp else 10.dp,
                vertical = if (isTv) 7.dp else 6.dp
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 6.dp else 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (!isFocused && !isSelected) accentColor else contentColor,
                modifier = Modifier.size(if (isTv) 16.dp else 15.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = if (isTv) 13.sp else 12.sp,
                fontWeight = if (isSelected || isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Super-simple, joyful, all-in-one Kids Home experience shared across Android TV & Mobile.
 *
 * Everything a kid wants is right here on Home with full, clearly readable titles:
 * - Clean single-action Kids Spotlight Banner
 * - Keep Watching (resume with 1 tap)
 * - Live Kids Channels (strictly from the Live TV package chosen in the Control Panel)
 * - Kids Collections (strictly opt-in Brand Cards assigned in Control Panel)
 * - EVERY Kids Movie Category listed as its own horizontal row
 * - EVERY Kids Series Category listed as its own horizontal row
 */
@Composable
fun KidsEasyHomeContent(
    profile: UserProfile,
    uiState: DashboardUiState,
    approvedBrandCards: List<BrandCardConfig>,
    isTv: Boolean,
    isCompactPortrait: Boolean,
    scrollState: LazyListState,
    onSwitchProfile: () -> Unit,
    onNavigateToLive: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onChannelClick: (LiveStream) -> Unit,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onResumeHistory: (PlaybackHistory) -> Unit,
    onToggleFavoriteMovie: (Movie) -> Unit,
    onToggleFavoriteSeries: (Series) -> Unit,
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit,
    modifier: Modifier = Modifier,
    initialFocusRequester: FocusRequester? = null,
    topBarFocusRequester: FocusRequester? = null,
    heroLogoUrls: Map<String, String?> = uiState.heroLogoUrls,
    onResolveSpotlightLogo: (heroKey: String, streamId: Long, rawTitle: String, isSeries: Boolean, knownTmdbId: Int?) -> Unit = { _, _, _, _, _ -> }
) {
    val palette = LocalBrandPalette.current
    val horizontalPad = if (isTv) 28.dp else 16.dp
    val coroutineScope = rememberCoroutineScope()
    val heroFocusRequester = initialFocusRequester ?: remember { FocusRequester() }

    val movieCategoryRows = remember(uiState.categoryRows) {
        uiState.categoryRows.filter { it.type == "movie" && it.items.isNotEmpty() }
    }
    val seriesCategoryRows = remember(uiState.categoryRows) {
        uiState.categoryRows.filter { it.type == "series" && it.items.isNotEmpty() }
    }

    val spotlightItem = remember(uiState.recentlyAddedMovies, uiState.recentlyAddedSeries, uiState.recentlyAdded, uiState.categoryRows) {
        uiState.recentlyAdded.firstOrNull { item ->
            when (item) {
                is Movie -> !item.backdropUrl.isNullOrBlank() || !item.streamIcon.isNullOrBlank()
                is Series -> !item.backdropUrl.isNullOrBlank() || !item.cover.isNullOrBlank()
                else -> false
            }
        } ?: uiState.recentlyAddedMovies.firstOrNull()
            ?: uiState.recentlyAddedSeries.firstOrNull()
            ?: uiState.categoryRows.firstOrNull()?.items?.firstOrNull()
    }

    LaunchedEffect(spotlightItem) {
        when (spotlightItem) {
            is Movie -> onResolveSpotlightLogo(
                "movie:${spotlightItem.id}",
                spotlightItem.id,
                spotlightItem.name,
                false,
                spotlightItem.tmdbId.toInt().takeIf { it > 0 }
            )
            is Series -> onResolveSpotlightLogo(
                "series:${spotlightItem.id}",
                spotlightItem.id,
                spotlightItem.name,
                true,
                spotlightItem.tmdbId.toInt().takeIf { it > 0 }
            )
        }
    }

    // Live channels strictly from the Control Panel's chosen Kids Home Live Package
    val liveChannels = uiState.kidsLiveChannels
    val fallbackMovies = remember(uiState.recentlyAddedMovies, uiState.topRatedMovies) {
        (uiState.recentlyAddedMovies + uiState.topRatedMovies).distinctBy { it.id }
    }
    val fallbackSeries = remember(uiState.recentlyAddedSeries, uiState.topRatedSeries) {
        (uiState.recentlyAddedSeries + uiState.topRatedSeries).distinctBy { it.id }
    }

    val hasAnyContent = spotlightItem != null ||
        uiState.continueWatching.isNotEmpty() ||
        liveChannels.isNotEmpty() ||
        approvedBrandCards.isNotEmpty() ||
        movieCategoryRows.isNotEmpty() ||
        seriesCategoryRows.isNotEmpty() ||
        fallbackMovies.isNotEmpty() ||
        fallbackSeries.isNotEmpty()

    // Identify which shelf renders directly underneath the Hero so pressing D-pad UP from it
    // always scrolls LazyColumn back to (0, 0) and restores focus onto the Hero instead of
    // skipping over a recycled off-screen Hero straight to the top navbar.
    val firstShelfAfterHeroKey = when {
        liveChannels.isNotEmpty() -> "live"
        uiState.continueWatching.isNotEmpty() -> "continue"
        approvedBrandCards.isNotEmpty() -> "brands"
        movieCategoryRows.isNotEmpty() -> "movie_cat_0"
        fallbackMovies.isNotEmpty() -> "fallback_movies"
        seriesCategoryRows.isNotEmpty() -> "series_cat_0"
        fallbackSeries.isNotEmpty() -> "fallback_series"
        else -> null
    }

    val scrollToHeroOnUpModifier = remember(isTv, spotlightItem != null, scrollState, heroFocusRequester) {
        if (isTv && spotlightItem != null) {
            Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp) {
                    coroutineScope.launch {
                        scrollState.scrollToItem(0, 0)
                        withFrameNanos { }
                        if (runCatching { heroFocusRequester.requestFocus() }.isFailure) {
                            withFrameNanos { }
                            runCatching { heroFocusRequester.requestFocus() }
                        }
                    }
                    true
                } else {
                    false
                }
            }
        } else {
            Modifier
        }
    }

    fun shelfUpModifier(key: String): Modifier =
        if (firstShelfAfterHeroKey == key) scrollToHeroOnUpModifier else Modifier

    val movieBadgeLabel = stringResource(R.string.nav_movies)
    val seriesBadgeLabel = stringResource(R.string.nav_series)

    LazyColumn(
        state = scrollState,
        modifier = modifier
            .fillMaxSize()
            .then(if (isTv) Modifier.focusProperties { canFocus = false } else Modifier),
        contentPadding = PaddingValues(
            top = if (isTv) 6.dp else 10.dp,
            bottom = if (isTv) 48.dp else 96.dp
        ),
        verticalArrangement = Arrangement.spacedBy(if (isTv) 22.dp else 18.dp)
    ) {
        // Mobile Portrait Greeting Banner (TV & Landscape already show this inside KidsOnlyTopNavbar)
        if (isCompactPortrait) {
            item(key = "kids_portrait_welcome_header") {
                KidsPortraitWelcomeHeader(
                    profile = profile,
                    onSwitchProfile = onSwitchProfile,
                    modifier = Modifier.padding(horizontal = horizontalPad)
                )
            }
        }

        // 1. SIMPLE KIDS SPOTLIGHT BANNER (1 clear Play Now + My List, zero clutter)
        if (spotlightItem != null) {
            item(key = "kids_spotlight_hero") {
                val heroScrollEnsureModifier = Modifier
                    .padding(horizontal = horizontalPad)
                    .onFocusChanged { state ->
                        if (state.hasFocus && (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0)) {
                            coroutineScope.launch {
                                scrollState.animateScrollToItem(0, 0)
                            }
                        }
                    }
                when (spotlightItem) {
                    is Movie -> {
                        val heroKey = "movie:${spotlightItem.id}"
                        var isFav by remember(heroKey) { mutableStateOf(spotlightItem.isFavorite) }
                        MeemDynamicHeroSection(
                            title = resolveCardDisplayTitle(spotlightItem.name),
                            backdropUrl = spotlightItem.backdropUrl ?: spotlightItem.streamIcon,
                            statusBadge = stringResource(R.string.profiles_kids_badge),
                            subtitle = spotlightItem.plot,
                            tmdbLogoUrl = heroLogoUrls[heroKey],
                            isInWatchlist = isFav,
                            onWatchNow = { onMovieClick(spotlightItem) },
                            onToggleWatchlist = {
                                isFav = !isFav
                                onToggleFavoriteMovie(spotlightItem)
                            },
                            onDetails = { onMovieClick(spotlightItem) },
                            isTv = isTv,
                            heroHeight = if (isTv) 310.dp else 235.dp,
                            showDetailsButton = false,
                            watchFocusRequester = heroFocusRequester,
                            upFocusRequester = if (isTv) topBarFocusRequester else null,
                            modifier = heroScrollEnsureModifier
                        )
                    }

                    is Series -> {
                        val heroKey = "series:${spotlightItem.id}"
                        var isFav by remember(heroKey) { mutableStateOf(spotlightItem.isFavorite) }
                        MeemDynamicHeroSection(
                            title = resolveCardDisplayTitle(spotlightItem.name),
                            backdropUrl = spotlightItem.backdropUrl ?: spotlightItem.cover,
                            statusBadge = stringResource(R.string.profiles_kids_badge),
                            subtitle = spotlightItem.plot,
                            tmdbLogoUrl = heroLogoUrls[heroKey],
                            isInWatchlist = isFav,
                            onWatchNow = { onSeriesClick(spotlightItem) },
                            onToggleWatchlist = {
                                isFav = !isFav
                                onToggleFavoriteSeries(spotlightItem)
                            },
                            onDetails = { onSeriesClick(spotlightItem) },
                            isTv = isTv,
                            heroHeight = if (isTv) 310.dp else 235.dp,
                            showDetailsButton = false,
                            watchFocusRequester = heroFocusRequester,
                            upFocusRequester = if (isTv) topBarFocusRequester else null,
                            modifier = heroScrollEnsureModifier
                        )
                    }
                }
            }
        }

        // 2. LIVE KIDS CHANNELS — STRICTLY FROM THE CONTROL PANEL'S CHOSEN LIVE PACKAGE
        if (liveChannels.isNotEmpty()) {
            item(key = "kids_live_channels_row") {
                val liveRowTitle = uiState.kidsHomeLivePackageName
                    ?.let { resolveCardDisplayTitle(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.kids_row_live_channels)
                KidsSectionShelf(
                    title = liveRowTitle,
                    badgeLabel = "LIVE",
                    icon = Icons.Rounded.LiveTv,
                    accentColor = Color(0xFF38BDF8),
                    isTv = isTv,
                    horizontalPad = horizontalPad
                ) {
                    LazyRow(
                        modifier = Modifier
                            .then(shelfUpModifier("live"))
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp)
                    ) {
                        items(liveChannels, key = { "kids_live_${it.id}" }) { channel ->
                            KidsLiveChannelCard(
                                channel = channel,
                                isTv = isTv,
                                focusRequester = if (spotlightItem == null && channel.id == liveChannels.first().id) {
                                    heroFocusRequester
                                } else {
                                    null
                                },
                                onClick = { onChannelClick(channel) }
                            )
                        }
                    }
                }
            }
        }

        // 3. KEEP WATCHING (Big visual resume cards with full readable titles)
        if (uiState.continueWatching.isNotEmpty()) {
            item(key = "kids_continue_watching") {
                KidsSectionShelf(
                    title = stringResource(R.string.kids_row_continue),
                    icon = Icons.Rounded.PlayArrow,
                    accentColor = Color(0xFF10B981),
                    isTv = isTv,
                    horizontalPad = horizontalPad
                ) {
                    LazyRow(
                        modifier = Modifier
                            .then(shelfUpModifier("continue"))
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp),
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp)
                    ) {
                        items(uiState.continueWatching, key = { "kids_cw_${it.type}_${it.streamId}" }) { item ->
                            KidsContinueCard(
                                history = item,
                                isTv = isTv,
                                onClick = { onResumeHistory(item) }
                            )
                        }
                    }
                }
            }
        }

        // 4. KIDS BRAND CARDS (Strictly opt-in — ONLY shown if admin explicitly assigned Brand Cards in Control Panel)
        if (approvedBrandCards.isNotEmpty()) {
            item(key = "kids_approved_brand_cards") {
                Box(modifier = shelfUpModifier("brands")) {
                    DynamicBrandCardsRow(
                        cards = approvedBrandCards,
                        onCardClick = onDynamicBrandCardClick,
                        title = stringResource(R.string.kids_row_collections),
                        isTv = isTv,
                        horizontalPadding = horizontalPad,
                        cardWidth = if (isTv) 216.dp else 168.dp
                    )
                }
            }
        }

        // 5. ALL KIDS MOVIE CATEGORIES — EACH LISTED DIRECTLY AS ITS OWN ROW ON HOME
        if (movieCategoryRows.isNotEmpty()) {
            val movieAccents = listOf(
                Color(0xFFF59E0B),
                Color(0xFFF97316),
                Color(0xFF10B981),
                Color(0xFF06B6D4)
            )
            movieCategoryRows.forEachIndexed { idx, row ->
                val accent = movieAccents[idx % movieAccents.size]
                val cleanTitle = resolveCardDisplayTitle(row.categoryName).ifBlank { row.categoryName }
                item(key = "kids_movie_cat_${row.categoryId}") {
                    KidsSectionShelf(
                        title = cleanTitle,
                        badgeLabel = movieBadgeLabel,
                        icon = Icons.Rounded.Movie,
                        accentColor = accent,
                        isTv = isTv,
                        horizontalPad = horizontalPad
                    ) {
                        LazyRow(
                            modifier = Modifier
                                .then(if (idx == 0) shelfUpModifier("movie_cat_0") else Modifier)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp),
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp)
                        ) {
                            items(row.items, key = { item ->
                                val id = (item as? Movie)?.id ?: item.hashCode().toLong()
                                "kids_mcat_${row.categoryId}_$id"
                            }) { item ->
                                val movie = item as? Movie ?: return@items
                                KidsMediaPosterCard(
                                    title = resolveCardDisplayTitle(movie.name),
                                    imageUrl = movie.streamIcon ?: movie.backdropUrl,
                                    accentColor = accent,
                                    isTv = isTv,
                                    onClick = { onMovieClick(movie) }
                                )
                            }
                        }
                    }
                }
            }
        } else if (fallbackMovies.isNotEmpty()) {
            item(key = "kids_fun_movies_fallback") {
                KidsSectionShelf(
                    title = stringResource(R.string.kids_row_movies),
                    badgeLabel = stringResource(R.string.nav_movies),
                    icon = Icons.Rounded.Movie,
                    accentColor = Color(0xFFF59E0B),
                    isTv = isTv,
                    horizontalPad = horizontalPad
                ) {
                    LazyRow(
                        modifier = Modifier
                            .then(shelfUpModifier("fallback_movies"))
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp),
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp)
                    ) {
                        items(fallbackMovies, key = { "kids_mv_${it.id}" }) { movie ->
                            KidsMediaPosterCard(
                                title = resolveCardDisplayTitle(movie.name),
                                imageUrl = movie.streamIcon ?: movie.backdropUrl,
                                accentColor = Color(0xFFF59E0B),
                                isTv = isTv,
                                onClick = { onMovieClick(movie) }
                            )
                        }
                    }
                }
            }
        }

        // 6. ALL KIDS SERIES CATEGORIES — EACH LISTED DIRECTLY AS ITS OWN ROW ON HOME
        if (seriesCategoryRows.isNotEmpty()) {
            val seriesAccents = listOf(
                Color(0xFFA855F7),
                Color(0xFFEC4899),
                Color(0xFF38BDF8),
                Color(0xFF8B5CF6)
            )
            seriesCategoryRows.forEachIndexed { idx, row ->
                val accent = seriesAccents[idx % seriesAccents.size]
                val cleanTitle = resolveCardDisplayTitle(row.categoryName).ifBlank { row.categoryName }
                item(key = "kids_series_cat_${row.categoryId}") {
                    KidsSectionShelf(
                        title = cleanTitle,
                        badgeLabel = seriesBadgeLabel,
                        icon = Icons.Rounded.Tv,
                        accentColor = accent,
                        isTv = isTv,
                        horizontalPad = horizontalPad
                    ) {
                        LazyRow(
                            modifier = Modifier
                                .then(if (idx == 0) shelfUpModifier("series_cat_0") else Modifier)
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp),
                            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp)
                        ) {
                            items(row.items, key = { item ->
                                val id = (item as? Series)?.id ?: item.hashCode().toLong()
                                "kids_scat_${row.categoryId}_$id"
                            }) { item ->
                                val series = item as? Series ?: return@items
                                KidsMediaPosterCard(
                                    title = resolveCardDisplayTitle(series.name),
                                    imageUrl = series.cover ?: series.backdropUrl,
                                    accentColor = accent,
                                    isTv = isTv,
                                    onClick = { onSeriesClick(series) }
                                )
                            }
                        }
                    }
                }
            }
        } else if (fallbackSeries.isNotEmpty()) {
            item(key = "kids_cartoon_series_fallback") {
                KidsSectionShelf(
                    title = stringResource(R.string.kids_row_series),
                    badgeLabel = stringResource(R.string.nav_series),
                    icon = Icons.Rounded.Tv,
                    accentColor = Color(0xFFA855F7),
                    isTv = isTv,
                    horizontalPad = horizontalPad
                ) {
                    LazyRow(
                        modifier = Modifier
                            .then(shelfUpModifier("fallback_series"))
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp),
                        contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 6.dp)
                    ) {
                        items(fallbackSeries, key = { "kids_sr_${it.id}" }) { series ->
                            KidsMediaPosterCard(
                                title = resolveCardDisplayTitle(series.name),
                                imageUrl = series.cover ?: series.backdropUrl,
                                accentColor = Color(0xFFA855F7),
                                isTv = isTv,
                                onClick = { onSeriesClick(series) }
                            )
                        }
                    }
                }
            }
        }

        // 7. FRIENDLY EMPTY STATE (if admin hasn't assigned any Kids content yet)
        if (!hasAnyContent) {
            item(key = "kids_empty_state") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.divider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = horizontalPad, vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChildCare,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(52.dp)
                        )
                        Text(
                            text = stringResource(R.string.kids_empty_title),
                            color = palette.textPrimary,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.kids_empty_subtitle),
                            color = palette.textSecondary,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KidsPortraitWelcomeHeader(
    profile: UserProfile,
    onSwitchProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFF59E0B).copy(alpha = 0.16f),
                            Color(0xFF38BDF8).copy(alpha = 0.10f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                ProfileAvatarBadge(
                    profile = profile,
                    size = 40.dp
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.kids_home_greeting, profile.name),
                            color = palette.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(shape = CircleShape, color = Color(0xFFF59E0B)) {
                            Text(
                                text = stringResource(R.string.profiles_kids_badge),
                                color = Color.Black,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.kids_home_subtitle),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(shapes.buttonShape)
                    .background(palette.surfaceElevated)
                    .border(1.dp, palette.divider, shapes.buttonShape)
                    .clickable(onClick = onSwitchProfile)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = palette.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.profiles_switch_title),
                        color = palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun KidsSectionShelf(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    isTv: Boolean,
    horizontalPad: Dp,
    badgeLabel: String? = null,
    content: @Composable () -> Unit
) {
    val palette = LocalBrandPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (isTv) 34.dp else 28.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.22f))
                    .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(if (isTv) 20.dp else 17.dp)
                )
            }
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = if (isTv) 21.sp else 17.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                lineHeight = if (isTv) 25.sp else 21.sp,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!badgeLabel.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = badgeLabel.uppercase(),
                        color = accentColor,
                        fontSize = if (isTv) 11.sp else 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        }
        content()
    }
}

@Composable
private fun KidsLiveChannelCard(
    channel: LiveStream,
    isTv: Boolean,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "kidsLiveCardScale"
    )
    val cardShape = RoundedCornerShape(20.dp)
    val cardWidth = if (isTv) 236.dp else 172.dp

    Column(
        modifier = Modifier
            .width(cardWidth)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(if (isFocused) palette.surfaceElevated else palette.surface)
            .border(
                width = if (isFocused) 3.dp else 1.2.dp,
                color = if (isFocused) Color(0xFF38BDF8) else palette.divider,
                shape = cardShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(if (isTv) 14.dp else 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTv) 96.dp else 74.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.background.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
            if (!channel.streamIcon.isNullOrBlank()) {
                AsyncImage(
                    model = channel.streamIcon,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.LiveTv,
                    contentDescription = channel.name,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(38.dp)
                )
            }
            Surface(
                shape = CircleShape,
                color = Color(0xFFEF4444),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = resolveCardDisplayTitle(channel.name),
            color = if (isFocused) Color(0xFF38BDF8) else palette.textPrimary,
            fontSize = if (isTv) 15.sp else 13.5.sp,
            fontWeight = FontWeight.Bold,
            minLines = 2,
            maxLines = 2,
            lineHeight = if (isTv) 19.sp else 17.sp,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun KidsContinueCard(
    history: PlaybackHistory,
    isTv: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "kidsContinueScale"
    )
    val cardShape = RoundedCornerShape(20.dp)
    val cardWidth = if (isTv) 288.dp else 224.dp
    val progress = if (history.durationMs > 0L) {
        (history.lastPositionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0.05f, 1f)
    } else 0.25f

    Box(
        modifier = Modifier
            .width(cardWidth)
            .aspectRatio(16f / 10f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(palette.surface)
            .border(
                width = if (isFocused) 3.dp else 1.2.dp,
                color = if (isFocused) Color(0xFF10B981) else palette.divider,
                shape = cardShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        val img = history.backdropUrl ?: history.posterUrl
        if (!img.isNullOrBlank()) {
            AsyncImage(
                model = img,
                contentDescription = history.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.38f to Color.Black.copy(alpha = 0.28f),
                        1.0f to Color.Black.copy(alpha = 0.92f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(if (isTv) 48.dp else 40.dp)
                .clip(CircleShape)
                .background(Color(0xFF10B981).copy(alpha = 0.92f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(if (isTv) 28.dp else 24.dp)
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = resolveCardDisplayTitle(history.name),
                color = Color.White,
                fontSize = if (isTv) 14.5.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                lineHeight = if (isTv) 18.sp else 16.sp,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.28f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10B981))
                )
            }
        }
    }
}

@Composable
private fun KidsMediaPosterCard(
    title: String,
    imageUrl: String?,
    accentColor: Color,
    isTv: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.07f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "kidsPosterScale"
    )
    val cardWidth = if (isTv) 196.dp else 148.dp
    val cardShape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.68f)
                .clip(cardShape)
                .background(palette.surface)
                .border(
                    width = if (isFocused) 3.5.dp else 1.2.dp,
                    color = if (isFocused) accentColor else palette.divider,
                    shape = cardShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = title,
                    tint = accentColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(44.dp)
                )
            }
        }
        Text(
            text = title,
            color = if (isFocused) accentColor else palette.textPrimary,
            fontSize = if (isTv) 15.sp else 13.5.sp,
            fontWeight = FontWeight.Bold,
            minLines = 2,
            maxLines = 2,
            lineHeight = if (isTv) 19.sp else 17.sp,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
