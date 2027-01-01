package com.eliteprime.app.ui.screens.series

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.eliteprime.app.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.eliteprime.app.ui.components.MeemFastImage
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.screens.home.MobileSeeMorePosterCard
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.TvSeriesScreen
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import com.eliteprime.app.util.HeroLanguagePrioritizer
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.ui.components.DynamicBrandCardsRow
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object MobileSeriesTheme {
    val Background: Color get() = AppColors.Canvas
    val PrimaryTeal: Color get() = AppColors.Brand
    val AccentCyan: Color get() = AppColors.BrandStrong
    val TextMuted: Color get() = AppColors.TextSecondary
}

private data class MobileSeriesHeroDetails(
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
    val series: Series
)

private fun Series.toMobileHeroDetails(): MobileSeriesHeroDetails {
    val cleaned = cleanStreamName(name)
    return MobileSeriesHeroDetails(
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
        series = this
    )
}

@Composable
fun SeriesScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = onBack,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit = onNavigateToSearch,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToFavorites: () -> Unit = onNavigateToSearch,
    onSeriesClick: (Series) -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit = { _, _ -> },
    onSeriesBrandClick: (brandId: String) -> Unit = {},
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()

    if (isTv) {
        TvSeriesScreen(
            onBack = onBack,
            onSeriesClick = onSeriesClick,
            onCategoryClick = onCategoryClick,
            onSeriesBrandClick = onSeriesBrandClick,
            onDynamicBrandCardClick = onDynamicBrandCardClick,
            onNavigateToLive = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToFavorites = onNavigateToFavorites,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onResumeHistoryItem = onResumeHistoryItem,
            viewModel = viewModel
        )
    } else {
        MobileSeriesScreenContent(
            onBack = onBack,
            onNavigateToHome = onNavigateToHome,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToLiveTv = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToFavorites = onNavigateToFavorites,
            onSeriesClick = onSeriesClick,
            onCategoryClick = onCategoryClick,
            onSeriesBrandClick = onSeriesBrandClick,
            onDynamicBrandCardClick = onDynamicBrandCardClick,
            onResumeHistoryItem = onResumeHistoryItem,
            viewModel = viewModel
        )
    }
}

@Composable
private fun MobileSeriesScreenContent(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onSeriesClick: (Series) -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onSeriesBrandClick: (brandId: String) -> Unit,
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit,
    onResumeHistoryItem: (PlaybackHistory) -> Unit,
    viewModel: SeriesViewModel
) {
    val context = LocalContext.current
    val activity = context as? Activity

    BackHandler {
        onBack()
    }

    val scrollState = rememberLazyListState()
    var showCategoriesPopup by remember { mutableStateOf(false) }

    val recentlyAdded by viewModel.recentlyAddedSeries.collectAsState()
    val trendingSeries by viewModel.trendingOnAppSeries.collectAsState()
    val topRated by viewModel.topRatedSeries.collectAsState()
    val categoryRows by viewModel.seriesCategoryRows.collectAsState()
    val seriesCategories by viewModel.seriesCategories.collectAsState()
    val continueWatching by viewModel.continueWatchingSeries.collectAsState()
    val seriesBrandCounts by viewModel.seriesBrandCounts.collectAsState()
    val heroLogoUrls by viewModel.heroLogoUrls.collectAsState()

    // --- MOBILE HERO POOL (Prioritizes Arabic & English categories over Kurdish/other languages) ---
    val categoryNameById = remember(seriesCategories, categoryRows) {
        buildMap {
            for (cat in seriesCategories) {
                put(cat.categoryId, cat.categoryName)
                put(cat.categoryId.trim(), cat.categoryName)
            }
            for (row in categoryRows) {
                put(row.categoryId, row.categoryName)
                put(row.categoryId.trim(), row.categoryName)
            }
        }
    }

    val eligibleBannerItems: List<MobileSeriesHeroDetails> = remember(trendingSeries, recentlyAdded, topRated, categoryRows, categoryNameById) {
        val prioritizedRowItems = categoryRows
            .sortedBy { HeroLanguagePrioritizer.classifyCategoryName(it.categoryName).rank }
            .take(8)
            .flatMap { it.items.take(12) }

        val candidates = (trendingSeries.map { it.media } + recentlyAdded + topRated + prioritizedRowItems)
            .map { it.toMobileHeroDetails() }

        HeroLanguagePrioritizer.selectHeroBannerItems(
            candidates = candidates,
            shuffleWithinTier = true,
            minPlotLength = 10,
            cleanTitleOf = { it.cleanTitle },
            categoryNameOf = { item ->
                val catId = item.series.remoteCategoryId
                if (catId.isNullOrBlank()) null else categoryNameById[catId] ?: categoryNameById[catId.trim()]
            },
            rawTitleOf = { it.rawTitle },
            overviewOf = { it.overview },
            hasArtworkOf = { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
        )
    }

    var currentHeroIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(eligibleBannerItems.size) {
        if (eligibleBannerItems.size > 1) {
            while (isActive) {
                delay(10000)
                currentHeroIndex = (currentHeroIndex + 1) % eligibleBannerItems.size
            }
        }
    }

    val safeHeroIndex = if (eligibleBannerItems.isNotEmpty()) currentHeroIndex % eligibleBannerItems.size else 0
    val currentHero: MobileSeriesHeroDetails? = remember(eligibleBannerItems, safeHeroIndex) {
        eligibleBannerItems.getOrNull(safeHeroIndex)
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncStartedMsg = stringResource(R.string.sync_started_toast)
    val syncSuccessMsg = stringResource(R.string.sync_success_toast)
    val syncFailedMsg = stringResource(R.string.sync_failed_toast)

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    MeemMobileRailScaffold(
        activeTab = MobileNavTab.SERIES,
        onTabSelected = { tab ->
            when (tab) {
                MobileNavTab.HOME -> onNavigateToHome()
                MobileNavTab.LIVE -> onNavigateToLiveTv()
                MobileNavTab.RADAR -> onNavigateToRadar()
                MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                MobileNavTab.MOVIES -> onNavigateToMovies()
                MobileNavTab.SERIES -> {}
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
        LazyColumn(
            state = scrollState,
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas),
            contentPadding = PaddingValues(
                top = if (isPortrait) 8.dp else 12.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. ASYMMETRIC EDITORIAL HERO STAGE
            item(key = "mobile_series_hero_stage") {
                if (isPortrait && eligibleBannerItems.isNotEmpty()) {
                    MeemPortraitHeroCarousel(
                        items = eligibleBannerItems,
                        key = { "series_hero_${it.series.id}" }
                    ) { hero ->
                        LaunchedEffect(hero.series.id) {
                            viewModel.resolveHeroLogo(
                                seriesId = hero.series.id,
                                rawTitle = hero.rawTitle,
                                knownTmdbId = hero.series.tmdbId.takeIf { it > 0L }?.toInt()
                            )
                        }
                        MeemPortraitEditorialHeroStage(
                            title = hero.cleanTitle,
                            overview = hero.overview,
                            posterUrl = hero.posterUrl,
                            backdropUrl = hero.backdropUrl,
                            rating = hero.voteAverage,
                            qualityTag = hero.qualityTag,
                            year = hero.year,
                            eyebrow = stringResource(R.string.nav_series),
                            tmdbLogoUrl = heroLogoUrls[hero.series.id]
                        ) {
                            MobilePrimaryButton(
                                text = stringResource(R.string.action_watch_series),
                                icon = Icons.Default.PlayArrow,
                                modifier = Modifier.weight(1f),
                                onClick = { onSeriesClick(hero.series) }
                            )
                            MobileSecondaryButton(
                                text = stringResource(R.string.action_details),
                                icon = Icons.Default.Info,
                                modifier = Modifier.weight(1f),
                                onClick = { onSeriesClick(hero.series) }
                            )
                        }
                    }
                } else {
                    currentHero?.let { hero ->
                        LaunchedEffect(hero.series.id) {
                            viewModel.resolveHeroLogo(
                                seriesId = hero.series.id,
                                rawTitle = hero.rawTitle,
                                knownTmdbId = hero.series.tmdbId.takeIf { it > 0L }?.toInt()
                            )
                        }
                        var localFav by remember(hero.series.id) { mutableStateOf(hero.series.isFavorite) }
                        com.eliteprime.app.ui.components.MeemDynamicHeroSection(
                            title = hero.cleanTitle,
                            backdropUrl = hero.backdropUrl ?: hero.posterUrl,
                            statusBadge = stringResource(R.string.nav_series),
                            subtitle = hero.overview,
                            tmdbLogoUrl = heroLogoUrls[hero.series.id],
                            isInWatchlist = localFav,
                            onWatchNow = { onSeriesClick(hero.series) },
                            onToggleWatchlist = {
                                localFav = !localFav
                                viewModel.toggleFavorite(hero.series)
                            },
                            onDetails = { onSeriesClick(hero.series) },
                            isTv = false,
                            heroHeight = 290.dp,
                            totalSlides = eligibleBannerItems.size,
                            activeSlideIndex = safeHeroIndex,
                            rating = hero.voteAverage,
                            year = hero.year,
                            qualityTag = hero.qualityTag,
                            genre = hero.genre,
                            primaryButtonLabel = stringResource(R.string.action_watch_series),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }

            // 2. CATEGORY BROWSER TRIGGER BAR
            if (seriesCategories.isNotEmpty()) {
                item(key = "mobile_series_category_browser_trigger") {
                    MeemCategoryBrowserTriggerBar(
                        title = stringResource(R.string.home_series_categories),
                        categoriesCount = seriesCategories.size,
                        onOpenBrowser = { showCategoriesPopup = true },
                        isTv = false,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // 2.5. BROWSE SERIES BY BRAND HORIZONTAL SHELF (Cloudflare Series surface cards with offline fallback)
            item(key = "mobile_browse_series_by_brand_shelf") {
                val brandConfig = LocalBrandConfig.current
                val isKidsProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids
                val seriesBrandCards = remember(brandConfig, isKidsProfile) {
                    val base = brandConfig.seriesBrandCards()
                    if (isKidsProfile) com.eliteprime.app.domain.model.KidsCatalogFilter.filterBrandCards(base, brandConfig.kidsProfile) else base
                }
                if (seriesBrandCards.isNotEmpty()) {
                    DynamicBrandCardsRow(
                        cards = seriesBrandCards,
                        onCardClick = onDynamicBrandCardClick,
                        title = stringResource(R.string.home_explore_by_brand),
                        isTv = false,
                        horizontalPadding = 16.dp,
                        cardWidth = 160.dp
                    )
                } else if (!isKidsProfile) {
                    BrowseSeriesByBrandShelf(
                        brandCounts = seriesBrandCounts,
                        onBrandClick = onSeriesBrandClick,
                        isTv = false
                    )
                }
            }

            // 3. WEEKLY TRENDING SERIES — 16:9 Editorial Landscape Cards
            if (trendingSeries.isNotEmpty()) {
                item(key = "mobile_trending_series_row") {
                    MobileSeriesSectionHeader(title = stringResource(R.string.trending_row_series_title)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(trendingSeries, key = { _, entry -> "trend_series_${entry.media.id}" }) { _, entry ->
                                val series = entry.media
                                val rating = if (series.rating > 0) String.format(java.util.Locale.US, "%.1f", series.rating) else null
                                MeemMobileEditorialLandscapeCard(
                                    rawTitle = series.name,
                                    artworkUrl = series.cover?.takeIf { it.isNotBlank() } ?: series.backdropUrl,
                                    rating = rating,
                                    trendingViewsCount = entry.viewsCount,
                                    isFavorite = series.isFavorite,
                                    onClick = { onSeriesClick(series) },
                                    onToggleFavorite = { viewModel.toggleFavorite(series) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. CONTINUE WATCHING (directly below Trending Now)
            if (continueWatching.isNotEmpty()) {
                item(key = "mobile_continue_watching_series_row") {
                    MobileSeriesSectionHeader(title = stringResource(R.string.home_continue_watching)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(
                                continueWatching,
                                key = { idx, h -> "s_cw_${h.type}_${h.streamId}_${h.seriesId ?: 0L}_$idx" }
                            ) { _, history ->
                                MobileSeriesContinueCard(
                                    history = history,
                                    onClick = { onResumeHistoryItem(history) }
                                )
                            }
                        }
                    }
                }
            }

            // 5. RECENTLY ADDED SERIES (directly below Continue Watching)
            if (recentlyAdded.isNotEmpty()) {
                item(key = "mobile_recently_added_series_row") {
                    MobileSeriesSectionHeader(title = stringResource(R.string.home_recently_added_series)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(recentlyAdded, key = { _, s -> s.id }) { _, series ->
                                val rating = if (series.rating > 0) String.format(java.util.Locale.US, "%.1f", series.rating) else null
                                MobilePosterCardWithTag(
                                    title = series.name,
                                    posterUrl = series.cover ?: series.backdropUrl,
                                    rating = rating,
                                    year = series.releaseDate?.take(4),
                                    onClick = { onSeriesClick(series) },
                                    isFavorite = series.isFavorite,
                                    onToggleFavorite = { viewModel.toggleFavorite(series) }
                                )
                            }
                        }
                    }
                }
            }

            // 6. TOP RATED SERIES
            if (topRated.isNotEmpty()) {
                item(key = "mobile_top_rated_series_row") {
                    MobileSeriesSectionHeader(title = stringResource(R.string.home_top_rated_series)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(topRated, key = { _, s -> s.id }) { _, series ->
                                val rating = if (series.rating > 0) String.format(java.util.Locale.US, "%.1f", series.rating) else null
                                MobilePosterCardWithTag(
                                    title = series.name,
                                    posterUrl = series.cover ?: series.backdropUrl,
                                    rating = rating,
                                    year = series.releaseDate?.take(4),
                                    onClick = { onSeriesClick(series) },
                                    isFavorite = series.isFavorite,
                                    onToggleFavorite = { viewModel.toggleFavorite(series) }
                                )
                            }
                        }
                    }
                }
            }

            // 7+. DYNAMIC XTREAM SERIES CATEGORIES
            itemsIndexed(categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    MobileSeriesSectionHeader(
                        title = categoryRow.categoryName,
                        onSeeAllClick = { onCategoryClick(categoryRow.categoryId, categoryRow.categoryName) }
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            val itemsToShow = categoryRow.items.take(30)
                            itemsIndexed(itemsToShow, key = { _, s -> s.id }) { _, series ->
                                val rating = if (series.rating > 0) String.format(java.util.Locale.US, "%.1f", series.rating) else null
                                MobilePosterCardWithTag(
                                    title = series.name,
                                    posterUrl = series.cover ?: series.backdropUrl,
                                    rating = rating,
                                    year = series.releaseDate?.take(4),
                                    onClick = { onSeriesClick(series) },
                                    isFavorite = series.isFavorite,
                                    onToggleFavorite = { viewModel.toggleFavorite(series) }
                                )
                            }
                            item {
                                MobileSeeMorePosterCard(
                                    title = stringResource(R.string.action_see_more),
                                    subtitle = categoryRow.categoryName,
                                    width = 106.dp,
                                    onClick = {
                                        onCategoryClick(categoryRow.categoryId, categoryRow.categoryName)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // MODAL CATEGORY BROWSER BOTTOM SHEET
    if (showCategoriesPopup) {
        MeemMobileCategoryBottomSheet(
            title = stringResource(R.string.home_all_series_categories),
            categories = seriesCategories,
            countProvider = { catId -> viewModel.getCategoryCount(catId) },
            onDismiss = { showCategoriesPopup = false },
            onCategoryClick = { catId, catName ->
                showCategoriesPopup = false
                onCategoryClick(catId, catName)
            }
        )
    }
}

// ============================================================================
// MOBILE HELPER COMPONENTS FOR SERIES
// ============================================================================

@Composable
private fun MobileSeriesHeroBadges(hero: MobileSeriesHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        hero.voteAverage?.let { rating ->
            Surface(
                color = MobileSeriesTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, MobileSeriesTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MobileSeriesTheme.PrimaryTeal,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = MobileSeriesTheme.PrimaryTeal,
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
                color = MobileSeriesTheme.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MobileSeriesSectionHeader(
    title: String,
    onSeeAllClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (onSeeAllClick != null) {
                Surface(
                    onClick = onSeeAllClick,
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.Surface,
                    border = BorderStroke(1.dp, AppColors.Outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_show_all),
                            color = AppColors.Brand,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.action_show_all),
                            tint = AppColors.Brand,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
        content()
    }
}

@Composable
private fun MobileTop10SeriesCategoriesRow(
    categories: List<Category>,
    viewModel: SeriesViewModel,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onShowAllClick: () -> Unit
) {
    val top10Categories = remember(categories) { categories.take(10) }

    MobileSeriesSectionHeader(title = stringResource(R.string.home_series_categories)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // First item: Prominent Show All Action Button
            item {
                Surface(
                    onClick = onShowAllClick,
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MobileSeriesTheme.PrimaryTeal.copy(alpha = 0.22f),
                    border = BorderStroke(1.5.dp, MobileSeriesTheme.PrimaryTeal)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = null,
                            tint = MobileSeriesTheme.PrimaryTeal,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.action_show_all),
                            color = MobileSeriesTheme.PrimaryTeal,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            itemsIndexed(top10Categories, key = { _, cat -> cat.id }) { _, category ->
                val count = remember(category.categoryId) {
                    viewModel.getCategoryCount(category.categoryId)
                }

                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161F2E))
                        .border(BorderStroke(1.dp, Color(0xFF2E3E56)), RoundedCornerShape(10.dp))
                        .clickable { onCategoryClick(category.categoryId, category.categoryName) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = category.categoryName,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (count > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MobileSeriesTheme.PrimaryTeal.copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$count",
                                    color = MobileSeriesTheme.PrimaryTeal,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileSeriesContinueCard(
    history: PlaybackHistory,
    onClick: () -> Unit
) {
    val cleanTitle = remember(history.name) { resolveCardDisplayTitle(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
    val validArtworkUrl = remember(history.backdropUrl, history.posterUrl) {
        history.backdropUrl?.takeIf { it.isNotBlank() } ?: history.posterUrl?.takeIf { it.isNotBlank() }
    }
    val progress = if (history.durationMs > 0) (history.lastPositionMs.toFloat() / history.durationMs).coerceIn(0.02f, 1f) else 0f

    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.CanvasElevated)
            .border(1.dp, AppColors.Outline, RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(AppColors.Surface)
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
                color = AppColors.Brand,
                trackColor = AppColors.Canvas.copy(alpha = 0.65f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cleanTitle,
                    color = AppColors.TextPrimary,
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
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(AppColors.BrandMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun MobileSeriesCategoriesPopupDialog(
    categories: List<Category>,
    viewModel: SeriesViewModel,
    onDismiss: () -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .wrapContentHeight(),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141820),
            border = BorderStroke(1.dp, MobileSeriesTheme.AccentCyan.copy(alpha = 0.5f)),
            tonalElevation = 16.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.home_all_series_categories),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_categories_available, categories.size),
                            color = MobileSeriesTheme.TextMuted,
                            fontSize = 11.sp
                        )
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(categories, key = { _, cat -> cat.id }) { _, category ->
                        val count = remember(category.categoryId) {
                            viewModel.getCategoryCount(category.categoryId)
                        }

                        Surface(
                            onClick = {
                                onDismiss()
                                onCategoryClick(category.categoryId, category.categoryName)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.06f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = MobileSeriesTheme.PrimaryTeal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = category.categoryName,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (count > 0) {
                                    Text(
                                        text = stringResource(R.string.home_series_count, count),
                                        color = MobileSeriesTheme.TextMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
