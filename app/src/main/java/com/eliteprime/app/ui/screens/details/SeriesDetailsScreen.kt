package com.eliteprime.app.ui.screens.details

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.domain.model.DownloadStatus
import com.eliteprime.app.ui.components.DetailTitleOrLogo
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.MeemEditorialSectionHeader
import com.eliteprime.app.ui.components.MeemMobileEpisodeRowCard
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.MobilePortraitSeriesDetailScreen
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@Composable
fun SeriesDetailsScreen(
    onBack: () -> Unit,
    onPlayEpisode: (Episode, String) -> Unit,
    onPlayLocal: (Long, String, String) -> Unit = { _, _, _ -> },
    onSeriesClick: (Series) -> Unit = {},
    viewModel: SeriesDetailsViewModel = hiltViewModel()
) {
    val seriesState by viewModel.series.collectAsState()
    val series = seriesState
    val tmdbLogoUrl by viewModel.tmdbLogoUrl.collectAsState()
    val seasons by viewModel.seasons.collectAsState()
    val selectedSeason by viewModel.selectedSeason.collectAsState()
    val resumeEpisode by viewModel.resumeEpisode.collectAsState()
    val episodeDownloads by viewModel.episodeDownloads.collectAsState()
    val relatedSeries by viewModel.relatedSeries.collectAsState()

    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val favAddedMsg = stringResource(R.string.fav_added)
    val favRemovedMsg = stringResource(R.string.fav_removed)

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    if (isPortrait && series != null) {
        MobilePortraitSeriesDetailScreen(
            series = series,
            tmdbLogoUrl = tmdbLogoUrl,
            seasons = seasons,
            selectedSeason = selectedSeason,
            resumeEpisode = resumeEpisode,
            episodeDownloads = episodeDownloads,
            relatedSeries = relatedSeries,
            onBack = onBack,
            onPlayEpisode = onPlayEpisode,
            onPlayEpisodeLocal = { episode, localPath ->
                onPlayLocal(episode.id, localPath, "${series.name} - ${episode.title}")
            },
            onDownloadEpisode = { episode -> viewModel.downloadEpisode(episode) },
            onSeriesClick = onSeriesClick,
            onSelectSeason = { viewModel.selectSeason(it) },
            onToggleFavorite = { viewModel.toggleFavorite(favAddedMsg, favRemovedMsg) }
        )
        return
    }

    val listState = rememberLazyListState()
    val playFocusRequester = remember { FocusRequester() }
    var heroHasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(series?.id) {
        if (series != null) {
            listState.scrollToItem(0, 0)
            if (isTv) {
                delay(150)
                runCatching { playFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(heroHasFocus) {
        if (heroHasFocus) {
            withFrameNanos { }
            if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                listState.animateScrollToItem(0, 0)
            }
        }
    }

    if (series == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = AppColors.Brand, strokeWidth = 2.5.dp)
        }
        return
    }

    val cleanTitle = remember(series.name) { resolveCardDisplayTitle(series.name) }
    val qualityTag = remember(series.name) { extractQualityTag(series.name) ?: "HD" }
    val languageTag = remember(series.name) { extractLanguageTag(series.name) }
    val yearTag = remember(series.releaseDate) { series.releaseDate?.take(4)?.takeIf { it.length == 4 } }
    val posterUrl = remember(series.cover, series.backdropUrl) {
        series.cover?.takeIf { it.isNotBlank() } ?: series.backdropUrl?.takeIf { it.isNotBlank() }
    }
    val backdropUrl = remember(series.backdropUrl, series.cover) {
        series.backdropUrl?.takeIf { it.isNotBlank() } ?: series.cover?.takeIf { it.isNotBlank() }
    }

    val targetEpisode = resumeEpisode
        ?: selectedSeason?.episodes?.firstOrNull()
        ?: seasons.firstOrNull()?.episodes?.firstOrNull()
    val targetDownload = targetEpisode?.let { episodeDownloads[it.id] }
    val isTargetDownloaded = targetDownload?.status == DownloadStatus.COMPLETED
    val targetLocalPath = targetDownload?.outputUri ?: targetDownload?.outputDisplayPath

    val creditItems = listOfNotNull(
        series.director?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_director) to it },
        series.cast?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_cast) to it }
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
            .safeDrawingPadding(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ITEM 0: TOP BAR + ASYMMETRIC SPLIT EDITORIAL SERIES SHOWCASE STAGE
        item(key = "mobile_land_series_hero_${series.id}") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .onFocusChanged { heroHasFocus = it.hasFocus },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        color = AppColors.CanvasElevated,
                        border = BorderStroke(1.dp, AppColors.Outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.generic_back),
                                tint = AppColors.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.generic_back),
                                color = AppColors.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Surface(
                        onClick = { viewModel.toggleFavorite(favAddedMsg, favRemovedMsg) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (series.isFavorite) AppColors.Live.copy(alpha = 0.16f) else AppColors.CanvasElevated,
                        border = BorderStroke(
                            1.dp,
                            if (series.isFavorite) AppColors.Live.copy(alpha = 0.6f) else AppColors.Outline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (series.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = if (series.isFavorite) AppColors.Live else AppColors.TextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(if (series.isFavorite) R.string.fav_remove else R.string.fav_add),
                                color = AppColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = AppColors.CanvasElevated,
                    border = BorderStroke(1.dp, AppColors.Outline),
                    shadowElevation = 10.dp
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (backdropUrl != null) {
                            SubcomposeAsyncImage(
                                model = backdropUrl,
                                contentDescription = null,
                                modifier = Modifier
                                    .matchParentSize()
                                    .alpha(0.18f),
                                contentScale = ContentScale.Crop
                            )
                        }

                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            AppColors.CanvasElevated.copy(alpha = 0.72f),
                                            AppColors.CanvasElevated.copy(alpha = 0.90f),
                                            AppColors.CanvasElevated.copy(alpha = 0.97f)
                                        )
                                    )
                                )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            // Angled Layered Poster
                            Box(
                                modifier = Modifier.size(144.dp, 202.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(130.dp, 190.dp)
                                        .offset(x = (-5).dp, y = 4.dp)
                                        .rotate(-4f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(AppColors.SurfaceEmphasis)
                                        .border(1.dp, AppColors.Brand.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
                                )

                                Surface(
                                    modifier = Modifier
                                        .size(130.dp, 190.dp)
                                        .offset(x = 4.dp),
                                    shape = RoundedCornerShape(18.dp),
                                    color = AppColors.Surface,
                                    border = BorderStroke(1.5.dp, AppColors.Outline),
                                    shadowElevation = 10.dp
                                ) {
                                    if (posterUrl != null) {
                                        SubcomposeAsyncImage(
                                            model = posterUrl,
                                            contentDescription = cleanTitle,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                            loading = { ShimmerBox(Modifier.fillMaxSize()) },
                                            error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                                        )
                                    } else {
                                        MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
                                    }
                                }
                            }

                            // Structured Metadata Rail
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AppColors.BrandMuted,
                                        border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = (series.genre?.takeIf { it.isNotBlank() } ?: stringResource(R.string.generic_series)).uppercase(),
                                            color = AppColors.Brand,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }

                                    if (series.rating > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = AppColors.Surface,
                                            border = BorderStroke(1.dp, AppColors.Outline)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(Icons.Default.Star, null, tint = AppColors.Gold, modifier = Modifier.size(11.dp))
                                                Text(
                                                    text = String.format(java.util.Locale.US, "%.1f", series.rating),
                                                    color = AppColors.TextPrimary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    InlineMetaPill(text = qualityTag)
                                    if (languageTag != null) InlineMetaPill(text = languageTag, accent = true)
                                    val seasonsLabel = if (seasons.isNotEmpty()) {
                                        if (seasons.size == 1) stringResource(R.string.detail_season_single)
                                        else stringResource(R.string.detail_seasons_count, seasons.size)
                                    } else null
                                    val trailingMeta = listOfNotNull(yearTag, seasonsLabel).joinToString(" • ")
                                    if (trailingMeta.isNotBlank()) {
                                        Text(
                                            text = trailingMeta,
                                            color = AppColors.TextSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                DetailTitleOrLogo(
                                    title = cleanTitle,
                                    logoUrl = tmdbLogoUrl,
                                    logoMaxHeight = 56.dp,
                                    logoMaxWidth = 280.dp,
                                    fontSize = 23.sp,
                                    lineHeight = 27.sp,
                                    maxLines = 2
                                )

                                if (!series.plot.isNullOrBlank()) {
                                    Text(
                                        text = series.plot!!,
                                        color = AppColors.TextSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = {
                                        targetEpisode?.let { ep ->
                                            if (isTargetDownloaded && targetLocalPath != null) {
                                                onPlayLocal(ep.id, targetLocalPath, "${series.name} - ${ep.title}")
                                            } else {
                                                onPlayEpisode(ep, "${series.name} - ${ep.title}")
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .focusRequester(playFocusRequester)
                                        .height(44.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isTargetDownloaded) AppColors.Success else AppColors.Brand,
                                        contentColor = AppColors.Canvas
                                    ),
                                    shape = RoundedCornerShape(18.dp),
                                    contentPadding = PaddingValues(horizontal = 20.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(19.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = when {
                                            resumeEpisode != null -> stringResource(
                                                R.string.detail_continue_episode,
                                                resumeEpisode!!.episodeNumber
                                            )
                                            else -> stringResource(R.string.detail_play_episode_1)
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ITEM 1: CREDITS STRIP
        if (creditItems.isNotEmpty()) {
            item(key = "mobile_land_series_credits_${series.id}") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = AppColors.CanvasElevated,
                    border = BorderStroke(1.dp, AppColors.Outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        creditItems.forEach { (label, value) ->
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = label.uppercase(),
                                    color = AppColors.TextTertiary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.7.sp
                                )
                                Text(
                                    text = value,
                                    color = AppColors.TextPrimary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // ITEM 2: SEASONS PILL SELECTOR + EPISODES
        if (seasons.isNotEmpty()) {
            item(key = "mobile_land_series_seasons_${series.id}") {
                MeemEditorialSectionHeader(
                    title = stringResource(R.string.detail_seasons_episodes),
                    horizontalPadding = 24.dp,
                    badge = selectedSeason?.let { stringResource(R.string.detail_episodes_count, it.episodes.size) }
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp)
                    ) {
                        items(seasons, key = { "land_season_${it.season.id}" }) { swE ->
                            val isSelected = selectedSeason?.season?.id == swE.season.id
                            Surface(
                                onClick = { viewModel.selectSeason(swE) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) AppColors.BrandMuted else AppColors.Surface,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) AppColors.Brand else AppColors.Outline
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = swE.season.name,
                                        color = if (isSelected) AppColors.Brand else AppColors.TextSecondary,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(AppColors.CanvasElevated)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "${swE.episodes.size}",
                                            color = if (isSelected) AppColors.Brand else AppColors.TextTertiary,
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

            selectedSeason?.episodes?.let { episodes ->
                items(episodes, key = { "land_ep_${it.id}" }) { episode ->
                    val dl = episodeDownloads[episode.id]
                    val isDownloaded = dl?.status == DownloadStatus.COMPLETED
                    val isDownloading = dl?.status == DownloadStatus.DOWNLOADING || dl?.status == DownloadStatus.PENDING
                    val localPath = dl?.outputUri ?: dl?.outputDisplayPath

                    Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                        MeemMobileEpisodeRowCard(
                            episode = episode,
                            fallbackImage = posterUrl,
                            isResumeEpisode = resumeEpisode?.id == episode.id,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            onClick = {
                                if (isDownloaded && localPath != null) {
                                    onPlayLocal(episode.id, localPath, "${series.name} - ${episode.title}")
                                } else {
                                    onPlayEpisode(episode, "${series.name} - ${episode.title}")
                                }
                            },
                            onDownloadClick = {
                                if (!isDownloaded && !isDownloading) {
                                    viewModel.downloadEpisode(episode)
                                }
                            }
                        )
                    }
                }
            }
        }

        // ITEM 3: MORE LIKE THIS SHELF
        if (relatedSeries.isNotEmpty()) {
            item(key = "mobile_land_series_related_${series.id}") {
                MeemEditorialSectionHeader(
                    title = stringResource(R.string.detail_more_like_this),
                    horizontalPadding = 24.dp,
                    badge = "${relatedSeries.size}"
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp)
                    ) {
                        items(relatedSeries, key = { "land_rel_series_${it.id}" }) { related ->
                            MobilePosterCardWithTag(
                                title = related.name,
                                posterUrl = related.cover ?: related.backdropUrl,
                                rating = if (related.rating > 0) String.format(java.util.Locale.US, "%.1f", related.rating) else null,
                                year = related.releaseDate?.take(4),
                                onClick = { onSeriesClick(related) }
                            )
                        }
                    }
                }
            }
        }
    }
}
