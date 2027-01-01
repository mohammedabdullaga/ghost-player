package com.eliteprime.app.ui.screens.home

import android.app.Activity
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.eliteprime.app.ui.components.MeemFastImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.domain.model.HomeShelfId
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.screens.radar.CompactRadarMatchCard
import com.eliteprime.app.ui.screens.radar.MatchChannelsDialog
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.TvHomeScreen
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object MobileTheme {
    val Background: Color get() = AppColors.Canvas
    val PrimaryTeal: Color get() = AppColors.Brand
    val AccentCyan: Color get() = AppColors.BrandStrong
    val TextMuted: Color get() = AppColors.TextSecondary
}

private data class MobileHeroDetails(
    val id: Long,
    val rawTitle: String,
    val cleanTitle: String,
    val overview: String?,
    val backdropUrl: String?,
    val posterUrl: String?,
    val voteAverage: Double?,
    val year: String?,
    val genre: String?,
    val qualityTag: String,
    val ratingTag: String,
    val type: String,
    val originalItem: Any
)

private fun Any.toMobileHeroDetails(): MobileHeroDetails? {
    return when (this) {
        is Movie -> {
            val cleaned = cleanStreamName(name)
            MobileHeroDetails(
                id = id,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = plot,
                backdropUrl = backdropUrl ?: streamIcon,
                posterUrl = streamIcon ?: backdropUrl,
                voteAverage = rating.takeIf { it > 0 },
                year = releaseDate?.take(4),
                genre = genre,
                qualityTag = if (name.contains("4K", ignoreCase = true)) "4K" else "FHD",
                ratingTag = "+16",
                type = "movie",
                originalItem = this
            )
        }
        is Series -> {
            val cleaned = cleanStreamName(name)
            MobileHeroDetails(
                id = id,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = plot,
                backdropUrl = backdropUrl ?: cover,
                posterUrl = cover ?: backdropUrl,
                voteAverage = rating.takeIf { it > 0 },
                year = releaseDate?.take(4),
                genre = genre,
                qualityTag = "FHD",
                ratingTag = "+16",
                type = "series",
                originalItem = this
            )
        }
        is PlaybackHistory -> {
            val cleaned = cleanStreamName(name)
            MobileHeroDetails(
                id = streamId,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = null,
                backdropUrl = backdropUrl ?: posterUrl,
                posterUrl = posterUrl ?: backdropUrl,
                voteAverage = null,
                year = null,
                genre = null,
                qualityTag = "HD",
                ratingTag = "+16",
                type = if (type.contains("series")) "series" else "movie",
                originalItem = this
            )
        }
        is TrendingItem<*> -> {
            val cleaned = cleanStreamName(title)
            MobileHeroDetails(
                id = tmdbId.toLong(),
                rawTitle = title,
                cleanTitle = cleaned,
                overview = overview,
                backdropUrl = backdropUrl ?: posterUrl,
                posterUrl = posterUrl ?: backdropUrl,
                voteAverage = voteAverage,
                year = releaseDate?.take(4),
                genre = genres.firstOrNull(),
                qualityTag = "4K",
                ratingTag = "+16",
                type = if (localMatch is Series) "series" else "movie",
                originalItem = localMatch ?: this
            )
        }
        else -> null
    }
}

@Composable
fun HomeScreen(
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToTrending: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToContinueWatching: () -> Unit,
    onMovieClick: (Movie) -> Unit = {},
    onSeriesClick: (Series) -> Unit = {},
    onChannelClick: (LiveStream) -> Unit = {},
    onCategoryClick: (categoryId: String, categoryName: String, type: String) -> Unit = { _, _, _ -> },
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    onPlayMatchChannel: (MatchedRadarChannel) -> Unit = {},
    onSearchTeam: (String) -> Unit = {},
    onBrandClick: (String) -> Unit = {},
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
    onNavigateToRegionalHub: (String) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()

    if (isTv) {
        TvHomeScreen(
            onNavigateToLive = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToFavorites = onNavigateToFavorites,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToTrending = onNavigateToTrending,
            onNavigateToContinueWatching = onNavigateToContinueWatching,
            onMovieClick = onMovieClick,
            onSeriesClick = onSeriesClick,
            onChannelClick = onChannelClick,
            onCategoryClick = onCategoryClick,
            onResumeHistoryItem = onResumeHistoryItem,
            onPlayMatchChannel = onPlayMatchChannel,
            onSearchTeam = onSearchTeam,
            onBrandClick = onBrandClick,
            onDynamicBrandCardClick = onDynamicBrandCardClick,
            onNavigateToRegionalHub = onNavigateToRegionalHub,
            viewModel = viewModel
        )
    } else {
        val configuration = LocalConfiguration.current
        if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            MobilePortraitHomeScreen(
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToLiveTv = onNavigateToLiveTv,
                onNavigateToRadar = onNavigateToRadar,
                onNavigateToMovies = onNavigateToMovies,
                onNavigateToSeries = onNavigateToSeries,
                onNavigateToTrending = onNavigateToTrending,
                onNavigateToDownloads = onNavigateToDownloads,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToContinueWatching = onNavigateToContinueWatching,
                onMovieClick = onMovieClick,
                onSeriesClick = onSeriesClick,
                onChannelClick = onChannelClick,
                onCategoryClick = onCategoryClick,
                onResumeHistoryItem = onResumeHistoryItem,
                onPlayMatchChannel = onPlayMatchChannel,
                onSearchTeam = onSearchTeam,
                onBrandClick = onBrandClick,
                onDynamicBrandCardClick = onDynamicBrandCardClick,
                onNavigateToRegionalHub = onNavigateToRegionalHub,
                viewModel = viewModel
            )
        } else {
            MobileHomeScreenContent(
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToLiveTv = onNavigateToLiveTv,
                onNavigateToRadar = onNavigateToRadar,
                onNavigateToCatchUp = onNavigateToCatchUp,
                onNavigateToMovies = onNavigateToMovies,
                onNavigateToSeries = onNavigateToSeries,
                onNavigateToTrending = onNavigateToTrending,
                onNavigateToDownloads = onNavigateToDownloads,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToContinueWatching = onNavigateToContinueWatching,
                onMovieClick = onMovieClick,
                onSeriesClick = onSeriesClick,
                onChannelClick = onChannelClick,
                onCategoryClick = onCategoryClick,
                onResumeHistoryItem = onResumeHistoryItem,
                onPlayMatchChannel = onPlayMatchChannel,
                onSearchTeam = onSearchTeam,
                onBrandClick = onBrandClick,
                onDynamicBrandCardClick = onDynamicBrandCardClick,
                onNavigateToRegionalHub = onNavigateToRegionalHub,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun MobileHomeScreenContent(
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToTrending: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToContinueWatching: () -> Unit,
    onMovieClick: (Movie) -> Unit = {},
    onSeriesClick: (Series) -> Unit = {},
    onChannelClick: (LiveStream) -> Unit = {},
    onCategoryClick: (categoryId: String, categoryName: String, type: String) -> Unit = { _, _, _ -> },
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    onPlayMatchChannel: (MatchedRadarChannel) -> Unit = {},
    onSearchTeam: (String) -> Unit = {},
    onBrandClick: (String) -> Unit = {},
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
    onNavigateToRegionalHub: (String) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val syncStartedMsg = stringResource(R.string.sync_started_toast)
    val syncSuccessMsg = stringResource(R.string.sync_success_toast)
    val syncFailedMsg = stringResource(R.string.sync_failed_toast)
    val cwRemovedMsg = stringResource(R.string.fav_removed)
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        showExitDialog = true
    }

    if (showExitDialog) {
        TvExitDialog(
            onConfirm = { activity?.finish() },
            onDismiss = { showExitDialog = false }
        )
    }

    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberLazyListState()

    uiState.selectedMatch?.let { selectedMatch ->
        MatchChannelsDialog(
            match = selectedMatch,
            isLoading = uiState.isLoadingMatchChannels,
            channels = uiState.matchedMatchChannels,
            isLoadingGoals = uiState.isLoadingMatchGoals,
            goals = uiState.matchGoals,
            onChannelClick = { matched ->
                viewModel.dismissMatchChannelsDialog()
                onPlayMatchChannel(matched)
            },
            onSearchTeam = { team ->
                viewModel.dismissMatchChannelsDialog()
                onSearchTeam(team)
            },
            onDismiss = { viewModel.dismissMatchChannelsDialog() }
        )
    }

    // --- MOBILE HERO POOL SELECTION & AUTO-SHUFFLE (STRICT: ONLY ITEMS WITH PLOT INFO) ---
    val eligibleHeroItems = remember(uiState.recentlyAdded, uiState.trendingMovies, uiState.continueWatching) {
        (uiState.recentlyAdded + uiState.trendingMovies + uiState.continueWatching)
            .mapNotNull { it.toMobileHeroDetails() }
            .filter { item ->
                val hasArtwork = !item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()
                val hasTitle = item.cleanTitle.isNotBlank()
                val hasPlotInfo = !item.overview.isNullOrBlank() && item.overview.trim().length > 10
                hasArtwork && hasTitle && hasPlotInfo
            }
            .distinctBy { it.cleanTitle }
            .shuffled()
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    val isSyncing by viewModel.isSyncing.collectAsState()
    val brandConfig = LocalBrandConfig.current
    val activeProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current
    val isKidsMode = activeProfile.isKids
    val isVelvetRose = LocalBrandPalette.current.isVelvetRose
    val homeBrandCards = remember(brandConfig, isKidsMode) {
        val raw = brandConfig.resolvedHomeBrandCards()
        if (isKidsMode) {
            com.eliteprime.app.domain.model.KidsCatalogFilter.filterBrandCards(raw, brandConfig.kidsProfile)
        } else {
            raw
        }
    }
    val enabledShelves = remember(uiState.homeShelves) {
        uiState.homeShelves.filter { it.enabled }.map { it.id }
    }
    val orderedHomeRows = remember(brandConfig.ui.homeRowOrder, enabledShelves, uiState.hasCustomHomeShelves, isKidsMode) {
        val base = resolveOrderedHomeRows(
            remoteRowOrder = brandConfig.ui.homeRowOrder,
            enabledLocalShelves = enabledShelves,
            hasCustomLocalOrder = uiState.hasCustomHomeShelves
        )
        if (isKidsMode) base.filterNot { it == "top_matches" } else base
    }

    val openProfilePicker = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current

    val homeContent: @Composable (Modifier) -> Unit = { listModifier ->
        if (isKidsMode) {
            com.eliteprime.app.ui.components.KidsEasyHomeContent(
                profile = activeProfile,
                uiState = uiState,
                approvedBrandCards = homeBrandCards,
                isTv = false,
                isCompactPortrait = false,
                scrollState = scrollState,
                onSwitchProfile = openProfilePicker,
                onNavigateToLive = onNavigateToLiveTv,
                onNavigateToMovies = onNavigateToMovies,
                onNavigateToSeries = onNavigateToSeries,
                onNavigateToFavorites = onNavigateToFavorites,
                onChannelClick = onChannelClick,
                onMovieClick = onMovieClick,
                onSeriesClick = onSeriesClick,
                onResumeHistory = onResumeHistoryItem,
                onToggleFavoriteMovie = { viewModel.toggleFavorite(it) },
                onToggleFavoriteSeries = { viewModel.toggleFavorite(it) },
                onDynamicBrandCardClick = onDynamicBrandCardClick,
                modifier = listModifier,
                onResolveSpotlightLogo = { heroKey, streamId, rawTitle, isSeries, knownTmdbId ->
                    viewModel.resolveHeroLogo(
                        heroKey = heroKey,
                        streamId = streamId,
                        rawTitle = rawTitle,
                        isSeries = isSeries,
                        knownTmdbId = knownTmdbId
                    )
                }
            )
        } else LazyColumn(
            state = scrollState,
            modifier = listModifier,
            contentPadding = PaddingValues(top = if (isVelvetRose) 6.dp else 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!isKidsMode && brandConfig.featuredEvent.isActive()) {
                item(key = "home_featured_event_strip") {
                    com.eliteprime.app.ui.components.MeemFeaturedEventStrip(
                        event = brandConfig.featuredEvent,
                        isTv = false,
                        onWatchClick = {
                            viewModel.resolveFeaturedEventChannel(
                                channelId = brandConfig.featuredEvent.resolvedChannelIdLong(),
                                channelName = brandConfig.featuredEvent.channelName
                            ) { resolvedChannel ->
                                if (resolvedChannel != null) {
                                    onChannelClick(resolvedChannel)
                                } else {
                                    onNavigateToLiveTv()
                                }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            orderedHomeRows.forEach { rowKey ->
                when (rowKey) {
                    "hero_stage" -> {
                        if (brandConfig.heroBanner.isActive()) {
                            item(key = "home_custom_hero_banner") {
                                MeemCustomHeroBannerSection(
                                    heroBanner = brandConfig.heroBanner,
                                    isTv = false,
                                    heroHeight = 232.dp,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        } else if (eligibleHeroItems.isNotEmpty()) {
                            item(key = "home_hero_carousel") {
                                MeemPortraitHeroCarousel(
                                    items = eligibleHeroItems,
                                    horizontalPadding = 16.dp,
                                    key = { "${it.type}_${it.id}_${it.cleanTitle}" }
                                ) { hero ->
                                    val openHero: () -> Unit = {
                                        when (val item = hero.originalItem) {
                                            is Movie -> onMovieClick(item)
                                            is Series -> onSeriesClick(item)
                                            is PlaybackHistory -> onResumeHistoryItem(item)
                                            is TrendingItem<*> -> {
                                                if (item.localMatch is Movie) onMovieClick(item.localMatch)
                                                else if (item.localMatch is Series) onSeriesClick(item.localMatch)
                                            }
                                        }
                                    }
                                    val heroKey = "${hero.type}:${hero.id}"
                                    LaunchedEffect(heroKey) {
                                        val knownTmdbId = when (val orig = hero.originalItem) {
                                            is Movie -> orig.tmdbId.toInt().takeIf { it > 0 }
                                            is Series -> orig.tmdbId.toInt().takeIf { it > 0 }
                                            is TrendingItem<*> -> orig.tmdbId.takeIf { it > 0 }
                                            else -> null
                                        }
                                        viewModel.resolveHeroLogo(
                                            heroKey = heroKey,
                                            streamId = hero.id,
                                            rawTitle = hero.rawTitle,
                                            isSeries = hero.type == "series",
                                            knownTmdbId = knownTmdbId
                                        )
                                    }
                                    val initialFav = when (val item = hero.originalItem) {
                                        is Movie -> item.isFavorite
                                        is Series -> item.isFavorite
                                        is TrendingItem<*> -> (item.localMatch as? Movie)?.isFavorite
                                            ?: (item.localMatch as? Series)?.isFavorite
                                            ?: false
                                        else -> false
                                    }
                                    var localWatchlistOverride by remember(heroKey) { mutableStateOf<Boolean?>(null) }
                                    val isInWatchlist = localWatchlistOverride
                                        ?: uiState.favoriteVod.any { fav ->
                                            when (fav) {
                                                is Movie -> hero.type == "movie" && fav.id == hero.id
                                                is Series -> hero.type == "series" && fav.id == hero.id
                                                else -> false
                                            }
                                        }
                                        || initialFav
                                    val toggleWatchlist: () -> Unit = {
                                        val nextState = !isInWatchlist
                                        when (val item = hero.originalItem) {
                                            is Movie -> {
                                                localWatchlistOverride = nextState
                                                viewModel.toggleFavorite(item)
                                            }
                                            is Series -> {
                                                localWatchlistOverride = nextState
                                                viewModel.toggleFavorite(item)
                                            }
                                            is TrendingItem<*> -> {
                                                when (val local = item.localMatch) {
                                                    is Movie -> {
                                                        localWatchlistOverride = nextState
                                                        viewModel.toggleFavorite(local)
                                                    }
                                                    is Series -> {
                                                        localWatchlistOverride = nextState
                                                        viewModel.toggleFavorite(local)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    MeemDynamicHeroSection(
                                        title = hero.cleanTitle,
                                        backdropUrl = hero.backdropUrl ?: hero.posterUrl,
                                        statusBadge = if (hero.type == "series") {
                                            stringResource(R.string.hero_badge_new_episode)
                                        } else {
                                            stringResource(R.string.hero_badge_featured)
                                        },
                                        subtitle = hero.overview,
                                        tmdbLogoUrl = uiState.heroLogoUrls[heroKey],
                                        isInWatchlist = isInWatchlist,
                                        onWatchNow = openHero,
                                        onToggleWatchlist = toggleWatchlist,
                                        onDetails = openHero,
                                        isTv = false,
                                        heroHeight = 290.dp,
                                        rating = hero.voteAverage,
                                        year = hero.year,
                                        qualityTag = hero.qualityTag,
                                        genre = hero.genre
                                    )
                                }
                            }
                        }
                    }

                    "brand_cards" -> {
                        if (homeBrandCards.isNotEmpty()) {
                            item(key = "home_cf_brand_cards_row") {
                                DynamicBrandCardsRow(
                                    cards = homeBrandCards,
                                    onCardClick = onDynamicBrandCardClick,
                                    title = stringResource(R.string.home_explore_by_brand),
                                    isTv = false,
                                    horizontalPadding = 16.dp,
                                    cardWidth = 176.dp
                                )
                            }
                        } else if (!isKidsMode) {
                            item(key = "home_explore_by_brand_row") {
                                ExploreByBrandShelf(
                                    onBrandClick = onBrandClick,
                                    isTv = false,
                                    horizontalPadding = 16.dp,
                                    cardWidth = 176.dp
                                )
                            }
                        }
                    }

                    "trending_turkish" -> {
                        if (uiState.turkishItems.isNotEmpty()) {
                            item(key = "home_turkish_row") {
                                CuratedMediaShelfRow(
                                    title = stringResource(R.string.home_trending_turkish),
                                    items = uiState.turkishItems,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    isTv = false,
                                    actionLabel = stringResource(R.string.action_see_more),
                                    onActionClick = { onNavigateToRegionalHub("turkish") }
                                )
                            }
                        }
                    }

                    "arabic_drama" -> {
                        if (uiState.arabicDramaItems.isNotEmpty()) {
                            item(key = "home_arabic_drama_row") {
                                CuratedMediaShelfRow(
                                    title = stringResource(R.string.home_arabic_drama),
                                    items = uiState.arabicDramaItems,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    isTv = false,
                                    actionLabel = stringResource(R.string.action_see_more),
                                    onActionClick = { onNavigateToRegionalHub("khaliji_shahid") }
                                )
                            }
                        }
                    }

                    "top_matches" -> {
                        if (uiState.topTeamMatches.isNotEmpty()) {
                            item(key = "home_top_matches_row") {
                                MobileSectionHeader(
                                    title = stringResource(R.string.home_top_matches_title),
                                    onClick = onNavigateToRadar
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 20.dp)
                                    ) {
                                        items(
                                            uiState.topTeamMatches,
                                            key = { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } }
                                        ) { match ->
                                            CompactRadarMatchCard(
                                                match = match,
                                                width = 232.dp,
                                                showLeagueLabel = true,
                                                onClick = { viewModel.onMatchClicked(match) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "trending_now" -> {
                        if (uiState.appTrendingItems.isNotEmpty()) {
                            item(key = "home_app_trending_row") {
                                MobileSectionHeader(title = stringResource(R.string.trending_row_home_title)) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp)
                                    ) {
                                        itemsIndexed(uiState.appTrendingItems, key = { idx, entry ->
                                            when (val media = entry.media) {
                                                is Movie -> "trend_m_${media.id}"
                                                is Series -> "trend_s_${media.id}"
                                                else -> "trend_$idx"
                                            }
                                        }) { _, entry ->
                                            val item = entry.media
                                            val title = when (item) {
                                                is Movie -> item.name
                                                is Series -> item.name
                                                else -> ""
                                            }
                                            val artworkUrl = when (item) {
                                                is Movie -> item.streamIcon?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                                                is Series -> item.cover?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                                                else -> null
                                            }
                                            val rating = when (item) {
                                                is Movie -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                                                is Series -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                                                else -> null
                                            }
                                            val isFav = when (item) {
                                                is Movie -> item.isFavorite
                                                is Series -> item.isFavorite
                                                else -> false
                                            }

                                            MeemMobileEditorialLandscapeCard(
                                                rawTitle = title,
                                                artworkUrl = artworkUrl,
                                                rating = rating,
                                                trendingViewsCount = entry.viewsCount,
                                                isFavorite = isFav,
                                                onClick = {
                                                    when (item) {
                                                        is Movie -> onMovieClick(item)
                                                        is Series -> onSeriesClick(item)
                                                    }
                                                },
                                                onToggleFavorite = {
                                                    when (item) {
                                                        is Movie -> viewModel.toggleFavorite(item)
                                                        is Series -> viewModel.toggleFavorite(item)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "continue_watching" -> {
                        if (uiState.continueWatching.isNotEmpty()) {
                            item(key = "home_continue_watching_row") {
                                MobileSectionHeader(
                                    title = stringResource(R.string.home_continue_watching),
                                    onClick = onNavigateToContinueWatching
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 20.dp)
                                    ) {
                                        itemsIndexed(
                                            uiState.continueWatching,
                                            key = { idx, h -> "cw_${h.type}_${h.streamId}_${h.seriesId ?: 0L}_$idx" }
                                        ) { _, history ->
                                            MobileContinueWatchingCard(
                                                history = history,
                                                onClick = { onResumeHistoryItem(history) },
                                                onRemove = {
                                                    viewModel.removeFromHistory(history)
                                                    Toast.makeText(context, cwRemovedMsg, Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "because_you_watched" -> {
                        val personalizedItems = uiState.becauseYouWatched.ifEmpty { uiState.recentlyAdded }
                        if (personalizedItems.isNotEmpty()) {
                            item(key = "home_because_you_watched_row") {
                                val rowTitle = if (uiState.becauseYouWatched.isNotEmpty()) {
                                    uiState.becauseYouWatchedAnchor?.takeIf { it.isNotBlank() }?.let {
                                        stringResource(R.string.home_because_you_watched, it)
                                    } ?: stringResource(R.string.home_picked_for_you)
                                } else {
                                    stringResource(R.string.home_recently_added)
                                }
                                MobileHomePosterShelf(
                                    title = rowTitle,
                                    items = personalizedItems,
                                    keyPrefix = "byw",
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    onToggleFavorite = { item ->
                                        when (item) {
                                            is Movie -> viewModel.toggleFavorite(item)
                                            is Series -> viewModel.toggleFavorite(item)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    "favorite_channels" -> {
                        if (uiState.favoriteChannels.isNotEmpty()) {
                            item(key = "home_fav_channels_row") {
                                MobileSectionHeader(
                                    title = stringResource(R.string.home_shelf_favorite_channels),
                                    onClick = onNavigateToFavorites
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 20.dp)
                                    ) {
                                        items(uiState.favoriteChannels, key = { "fav_ch_${it.id}" }) { channel ->
                                            MobileFavoriteChannelHomeCard(
                                                channel = channel,
                                                onClick = { onChannelClick(channel) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "favorite_vod" -> {
                        if (uiState.favoriteVod.isNotEmpty()) {
                            item(key = "home_fav_vod_row") {
                                MobileHomePosterShelf(
                                    title = stringResource(R.string.home_shelf_favorite_vod),
                                    items = uiState.favoriteVod,
                                    keyPrefix = "fav_vod",
                                    onHeaderClick = onNavigateToFavorites,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    onToggleFavorite = { item ->
                                        when (item) {
                                            is Movie -> viewModel.toggleFavorite(item)
                                            is Series -> viewModel.toggleFavorite(item)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    "top_rated_movies" -> {
                        if (uiState.topRatedMovies.isNotEmpty()) {
                            item(key = "home_top_rated_movies_row") {
                                MobileHomePosterShelf(
                                    title = stringResource(R.string.home_shelf_top_rated_movies),
                                    items = uiState.topRatedMovies,
                                    keyPrefix = "top_m",
                                    onHeaderClick = onNavigateToMovies,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    onToggleFavorite = { item ->
                                        if (item is Movie) viewModel.toggleFavorite(item)
                                    }
                                )
                            }
                        }
                    }

                    "top_rated_series" -> {
                        if (uiState.topRatedSeries.isNotEmpty()) {
                            item(key = "home_top_rated_series_row") {
                                MobileHomePosterShelf(
                                    title = stringResource(R.string.home_shelf_top_rated_series),
                                    items = uiState.topRatedSeries,
                                    keyPrefix = "top_s",
                                    onHeaderClick = onNavigateToSeries,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    onToggleFavorite = { item ->
                                        if (item is Series) viewModel.toggleFavorite(item)
                                    }
                                )
                            }
                        }
                    }

                    "movies" -> {
                        if (uiState.recentlyAddedMovies.isNotEmpty()) {
                            item(key = "home_recent_movies_row") {
                                MobileHomePosterShelf(
                                    title = stringResource(R.string.home_shelf_recent_movies),
                                    items = uiState.recentlyAddedMovies,
                                    keyPrefix = "rec_m",
                                    onHeaderClick = onNavigateToMovies,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    onToggleFavorite = { item ->
                                        if (item is Movie) viewModel.toggleFavorite(item)
                                    }
                                )
                            }
                        }
                    }

                    "recently_added_series" -> {
                        if (uiState.recentlyAddedSeries.isNotEmpty()) {
                            item(key = "home_recent_series_row") {
                                MobileHomePosterShelf(
                                    title = stringResource(R.string.home_shelf_recent_series),
                                    items = uiState.recentlyAddedSeries,
                                    keyPrefix = "rec_s",
                                    onHeaderClick = onNavigateToSeries,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    onToggleFavorite = { item ->
                                        if (item is Series) viewModel.toggleFavorite(item)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (isVelvetRose && !isKidsMode) {
        Column(modifier = Modifier.fillMaxSize()) {
            MeemSmartNavbar(
                activePill = SmartNavPill.HOME,
                onSelectPill = { pill ->
                    when (pill) {
                        SmartNavPill.HOME -> {}
                        SmartNavPill.TURKISH -> onNavigateToRegionalHub("turkish")
                        SmartNavPill.KHALIJI_SHAHID -> onNavigateToRegionalHub("khaliji_shahid")
                        SmartNavPill.SERIES -> onNavigateToSeries()
                        SmartNavPill.MOVIES -> onNavigateToMovies()
                        SmartNavPill.LIVE_TV -> onNavigateToLiveTv()
                    }
                },
                onOpenSearch = onNavigateToSearch,
                onOpenMyArea = onNavigateToFavorites,
                onOpenSettings = onNavigateToSettings,
                isTv = false,
                isCompactPortrait = false
            )
            homeContent(Modifier.weight(1f).fillMaxWidth())
        }
    } else {
        MeemMobileRailScaffold(
            activeTab = MobileNavTab.HOME,
            onTabSelected = { tab ->
                when (tab) {
                    MobileNavTab.HOME -> {}
                    MobileNavTab.LIVE -> onNavigateToLiveTv()
                    MobileNavTab.RADAR -> onNavigateToRadar()
                    MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                    MobileNavTab.MOVIES -> onNavigateToMovies()
                    MobileNavTab.SERIES -> onNavigateToSeries()
                    MobileNavTab.MY_AREA -> onNavigateToFavorites()
                    MobileNavTab.SEARCH -> onNavigateToSearch()
                }
            },
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onSyncClick = {
                Toast.makeText(context, syncStartedMsg, Toast.LENGTH_SHORT).show()
                viewModel.syncCatalog { success ->
                    Toast.makeText(
                        context,
                        if (success) syncSuccessMsg else syncFailedMsg,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            isSyncing = isSyncing
        ) {
            homeContent(Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun MobileHomePosterShelf(
    title: String,
    items: List<Any>,
    keyPrefix: String,
    onHeaderClick: (() -> Unit)? = null,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onToggleFavorite: (Any) -> Unit
) {
    MobileSectionHeader(title = title, onClick = onHeaderClick) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 20.dp)
        ) {
            itemsIndexed(items, key = { idx, item ->
                when (item) {
                    is Movie -> "${keyPrefix}_m_${item.id}"
                    is Series -> "${keyPrefix}_s_${item.id}"
                    else -> "${keyPrefix}_$idx"
                }
            }) { _, item ->
                val rawTitle = when (item) {
                    is Movie -> item.name
                    is Series -> item.name
                    else -> ""
                }
                val posterUrl = when (item) {
                    is Movie -> item.streamIcon ?: item.backdropUrl
                    is Series -> item.cover ?: item.backdropUrl
                    else -> null
                }
                val rating = when (item) {
                    is Movie -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                    is Series -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                    else -> null
                }
                val year = when (item) {
                    is Movie -> item.releaseDate?.take(4)
                    is Series -> item.releaseDate?.take(4)
                    else -> null
                }
                val isFav = when (item) {
                    is Movie -> item.isFavorite
                    is Series -> item.isFavorite
                    else -> false
                }

                MobilePosterCardWithTag(
                    title = rawTitle,
                    posterUrl = posterUrl,
                    rating = rating,
                    year = year,
                    onClick = {
                        when (item) {
                            is Movie -> onMovieClick(item)
                            is Series -> onSeriesClick(item)
                        }
                    },
                    isFavorite = isFav,
                    onToggleFavorite = { onToggleFavorite(item) }
                )
            }
        }
    }
}

@Composable
internal fun MobileFavoriteChannelHomeCard(
    channel: LiveStream,
    onClick: () -> Unit,
    width: Dp = 152.dp
) {
    val cleanName = remember(channel.name) { resolveCardDisplayTitle(channel.name) }
    val qualityTag = remember(channel.name) { extractQualityTag(channel.name) }
    val iconUrl = remember(channel.streamIcon) { channel.streamIcon?.takeIf { it.isNotBlank() } }

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Column(
        modifier = Modifier
            .width(width)
            .clip(brandStyle.cardShape)
            .background(AppColors.CanvasElevated)
            .border(brandStyle.borderWidthDp, AppColors.Outline, brandStyle.cardShape)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .background(AppColors.Surface),
            contentAlignment = Alignment.Center
        ) {
            MeemFastImage(
                url = iconUrl,
                contentDescription = cleanName,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                contentScale = ContentScale.Fit,
                targetWidthPx = 180,
                targetHeightPx = 180,
                logoScale = 0.45f
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                color = Color(0xFFD32F2F),
                shape = RoundedCornerShape(5.dp)
            ) {
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cleanName,
                color = AppColors.TextPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (qualityTag != null) {
                InlineMetaPill(text = qualityTag, inverted = false)
            }
        }
    }
}

// ============================================================================
// MOBILE HELPER COMPONENTS WITH TITLE TAGS
// ============================================================================

@Composable
private fun MobileHeroBadges(hero: MobileHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        hero.voteAverage?.let { rating ->
            Surface(
                color = MobileTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, MobileTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MobileTheme.PrimaryTeal,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = MobileTheme.PrimaryTeal,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(3.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
        ) {
            Text(
                text = hero.qualityTag,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        hero.year?.let { yr ->
            Text(
                text = yr,
                color = MobileTheme.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MobileSectionHeader(
    title: String,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        ) {
            Text(
                text = title,
                color = com.eliteprime.app.ui.theme.AppColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp
            )
        }
        content()
    }
}

@Composable
fun MobilePosterCardWithTag(
    title: String,
    posterUrl: String?,
    rating: String? = null,
    year: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trendingViewsCount: Long? = null
) {
    val context = LocalContext.current
    val favAddedMsg = stringResource(R.string.fav_added)
    val favRemovedMsg = stringResource(R.string.fav_removed)
    var showMenu by remember { mutableStateOf(false) }

    val cleanTitle = remember(title) { resolveCardDisplayTitle(title) }
    val languageTag = remember(title) { extractLanguageTag(title) }
    val qualityTag = remember(title) { extractQualityTag(title) }
    val validPosterUrl = remember(posterUrl) { posterUrl?.takeIf { it.isNotBlank() } }

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .width(106.dp)
                .clip(brandStyle.posterShape)
                .background(com.eliteprime.app.ui.theme.AppColors.CanvasElevated)
                .border(brandStyle.borderWidthDp, com.eliteprime.app.ui.theme.AppColors.Outline, brandStyle.posterShape)
                .pointerInput(title, isFavorite, onToggleFavorite) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = {
                            if (onToggleFavorite != null) {
                                showMenu = true
                            } else if (onLongClick != null) {
                                onLongClick()
                            }
                        }
                    )
                }
        ) {
            // Pure unobstructed 2:3 poster artwork — Ghost TV app logo fallback if missing/failed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(com.eliteprime.app.ui.theme.AppColors.Surface)
            ) {
                MeemFastImage(
                    url = validPosterUrl,
                    contentDescription = cleanTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    targetWidthPx = 300,
                    targetHeightPx = 450,
                    logoScale = 0.56f
                )
            }

            // Generous fixed-height bottom-docked metadata strip so rating & year never clip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cleanTitle,
                    color = com.eliteprime.app.ui.theme.AppColors.TextPrimary,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!rating.isNullOrBlank() && rating != "0.0") {
                        InlineMetaPill(text = "★ $rating")
                    }
                    if (!year.isNullOrBlank()) {
                        InlineMetaPill(text = year)
                    } else if (qualityTag != null) {
                        InlineMetaPill(text = qualityTag)
                    }
                    if (languageTag != null) {
                        InlineMetaPill(text = languageTag, accent = true)
                    }
                    if (trendingViewsCount != null && trendingViewsCount > 0L) {
                        InlineMetaPill(text = "🔥$trendingViewsCount", accent = true)
                    }
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite",
                            tint = com.eliteprime.app.ui.theme.AppColors.Live,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }
        }

        if (onToggleFavorite != null) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(Color(0xFF161C26))
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(if (isFavorite) R.string.fav_remove else R.string.fav_add),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                            contentDescription = null,
                            tint = if (isFavorite) Color(0xFFFF5252) else Color(0xFFFF4081),
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onToggleFavorite()
                        val msg = if (isFavorite) favRemovedMsg else favAddedMsg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
}

@Composable
fun MobileSeeMorePosterCard(
    title: String? = null,
    subtitle: String? = null,
    width: Dp = 106.dp,
    onClick: () -> Unit
) {
    val resolvedTitle = title ?: stringResource(R.string.action_see_more)
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Column(
        modifier = Modifier
            .width(width)
            .clip(brandStyle.posterShape)
            .background(
                Brush.verticalGradient(
                    listOf(AppColors.SurfaceEmphasis, AppColors.CanvasElevated)
                )
            )
            .border(brandStyle.borderWidthDp, AppColors.Brand.copy(alpha = 0.35f), brandStyle.posterShape)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = AppColors.Brand.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = resolvedTitle,
                            tint = AppColors.Brand,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = resolvedTitle,
                    color = AppColors.Brand,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .background(Color(0xFF11151D)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = subtitle ?: stringResource(R.string.action_browse_all),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun MobileContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val cleanTitle = remember(history.name) { resolveCardDisplayTitle(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val validArtworkUrl = remember(history.backdropUrl, history.posterUrl) {
        history.backdropUrl?.takeIf { it.isNotBlank() } ?: history.posterUrl?.takeIf { it.isNotBlank() }
    }
    val progress = if (history.durationMs > 0) (history.lastPositionMs.toFloat() / history.durationMs).coerceIn(0.02f, 1f) else 0f
    var showMenu by remember { mutableStateOf(false) }

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(brandStyle.cardShape)
            .background(com.eliteprime.app.ui.theme.AppColors.CanvasElevated)
            .border(brandStyle.borderWidthDp, com.eliteprime.app.ui.theme.AppColors.Outline, brandStyle.cardShape)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(com.eliteprime.app.ui.theme.AppColors.Surface)
        ) {
            MeemFastImage(
                url = validArtworkUrl,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthPx = 440,
                targetHeightPx = 248,
                logoScale = 0.48f
            )

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = com.eliteprime.app.ui.theme.AppColors.Brand,
                trackColor = com.eliteprime.app.ui.theme.AppColors.Canvas.copy(alpha = 0.65f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cleanTitle,
                    color = com.eliteprime.app.ui.theme.AppColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    lineHeight = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.height(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (history.seasonNumber != null && history.episodeNumber != null) {
                        InlineMetaPill(text = "S${history.seasonNumber} E${history.episodeNumber}", accent = true)
                    }
                    if (qualityTag != null) InlineMetaPill(text = qualityTag)
                    if (languageTag != null) InlineMetaPill(text = languageTag, accent = true)
                }
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.action_options),
                        tint = com.eliteprime.app.ui.theme.AppColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(Color(0xFF161C26))
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_remove_continue),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            showMenu = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}
