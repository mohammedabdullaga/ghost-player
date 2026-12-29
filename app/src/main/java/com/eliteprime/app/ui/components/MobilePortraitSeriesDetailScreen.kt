package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.domain.model.DownloadItem
import com.eliteprime.app.domain.model.DownloadStatus
import com.eliteprime.app.ui.screens.details.SeasonWithEpisodes
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.util.formatPositionMs

@Composable
fun MobilePortraitSeriesDetailScreen(
    series: Series,
    tmdbLogoUrl: String? = null,
    seasons: List<SeasonWithEpisodes> = emptyList(),
    selectedSeason: SeasonWithEpisodes? = null,
    resumeEpisode: Episode?,
    episodeDownloads: Map<Long, DownloadItem> = emptyMap(),
    relatedSeries: List<Series>,
    onBack: () -> Unit,
    onPlayEpisode: (Episode, String) -> Unit,
    onPlayEpisodeLocal: (Episode, String) -> Unit = { _, _ -> },
    onDownloadEpisode: (Episode) -> Unit = {},
    onSeriesClick: (Series) -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectSeason: (SeasonWithEpisodes) -> Unit = {}
) {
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. TOP UTILITY BAR (Back + Type Eyebrow + Favorite)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.BrandMuted,
                    border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = stringResource(R.string.nav_series).uppercase(),
                        color = AppColors.Brand,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    onClick = onToggleFavorite,
                    shape = RoundedCornerShape(14.dp),
                    color = if (series.isFavorite) AppColors.Live.copy(alpha = 0.16f) else AppColors.CanvasElevated,
                    border = BorderStroke(
                        1.dp,
                        if (series.isFavorite) AppColors.Live.copy(alpha = 0.6f) else AppColors.Outline
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (series.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (series.isFavorite) AppColors.Live else AppColors.TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // 2. GHOST EDITORIAL PORTRAIT SERIES SHOWCASE STAGE
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(24.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline),
                shadowElevation = 8.dp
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
                                Brush.verticalGradient(
                                    colors = listOf(
                                        AppColors.CanvasElevated.copy(alpha = 0.72f),
                                        AppColors.CanvasElevated.copy(alpha = 0.96f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Angled layered 2:3 poster showcase
                            Box(
                                modifier = Modifier.size(112.dp, 158.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(100.dp, 148.dp)
                                        .offset(x = (-4).dp, y = 3.dp)
                                        .rotate(-4f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(AppColors.SurfaceEmphasis)
                                        .border(1.dp, AppColors.Brand.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                                )

                                Surface(
                                    modifier = Modifier
                                        .size(100.dp, 148.dp)
                                        .offset(x = 3.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = AppColors.Surface,
                                    border = BorderStroke(1.dp, AppColors.Outline),
                                    shadowElevation = 8.dp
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

                            // Metadata Rail
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                series.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                                    Text(
                                        text = genre.uppercase(),
                                        color = AppColors.Brand,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.8.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                DetailTitleOrLogo(
                                    title = cleanTitle,
                                    logoUrl = tmdbLogoUrl,
                                    logoMaxHeight = 46.dp,
                                    logoMaxWidth = 200.dp,
                                    fontSize = 19.sp,
                                    lineHeight = 23.sp,
                                    maxLines = 3
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (series.rating > 0) {
                                        Surface(
                                            color = AppColors.Surface,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, AppColors.Outline)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Star,
                                                    contentDescription = null,
                                                    tint = AppColors.Gold,
                                                    modifier = Modifier.size(11.dp)
                                                )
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
                                    if (languageTag != null) {
                                        InlineMetaPill(text = languageTag, accent = true)
                                    }
                                }

                                val seasonsCountLabel = if (seasons.isNotEmpty()) {
                                    if (seasons.size == 1) stringResource(R.string.detail_season_single)
                                    else stringResource(R.string.detail_seasons_count, seasons.size)
                                } else null
                                val metaLine = listOfNotNull(yearTag, seasonsCountLabel).joinToString("  •  ")
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        color = AppColors.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Primary Pill CTA
                        Button(
                            onClick = {
                                targetEpisode?.let { ep ->
                                    if (isTargetDownloaded && targetLocalPath != null) {
                                        onPlayEpisodeLocal(ep, targetLocalPath)
                                    } else {
                                        onPlayEpisode(ep, series.name)
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isTargetDownloaded) AppColors.Success else AppColors.Brand,
                                contentColor = AppColors.Canvas
                            ),
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = when {
                                    resumeEpisode != null -> stringResource(
                                        R.string.detail_continue_episode,
                                        resumeEpisode.episodeNumber
                                    )
                                    selectedSeason != null -> stringResource(R.string.detail_play_episode_1)
                                    else -> stringResource(R.string.action_play_now)
                                },
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. STORY & CREDITS EDITORIAL CARD
        if (!series.plot.isNullOrBlank() || !series.director.isNullOrBlank() || !series.cast.isNullOrBlank()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = AppColors.CanvasElevated,
                    border = BorderStroke(1.dp, AppColors.Outline)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!series.plot.isNullOrBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.detail_story).uppercase(),
                                    color = AppColors.TextTertiary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = series.plot!!,
                                    color = AppColors.TextSecondary,
                                    fontSize = 13.5.sp,
                                    lineHeight = 21.sp
                                )
                            }
                        }

                        if (!series.director.isNullOrBlank() || !series.cast.isNullOrBlank()) {
                            if (!series.plot.isNullOrBlank()) {
                                HorizontalDivider(color = AppColors.Outline)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!series.director.isNullOrBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = stringResource(R.string.detail_director_prefix),
                                            color = AppColors.TextTertiary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = series.director!!,
                                            color = AppColors.TextPrimary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                if (!series.cast.isNullOrBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = stringResource(R.string.detail_cast_prefix),
                                            color = AppColors.TextTertiary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = series.cast!!,
                                            color = AppColors.TextPrimary,
                                            fontSize = 12.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. SEASON SELECTOR & EPISODES SECTION
        if (seasons.isNotEmpty()) {
            item {
                MeemEditorialSectionHeader(
                    title = stringResource(R.string.detail_seasons_episodes),
                    horizontalPadding = 16.dp,
                    badge = selectedSeason?.let { stringResource(R.string.detail_episodes_count, it.episodes.size) }
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        items(seasons, key = { "portrait_season_${it.season.id}" }) { seasonWithEps ->
                            val isSelected = selectedSeason?.season?.id == seasonWithEps.season.id
                            Surface(
                                onClick = { onSelectSeason(seasonWithEps) },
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
                                        text = seasonWithEps.season.name,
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
                                            text = "${seasonWithEps.episodes.size}",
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
                items(episodes, key = { "portrait_ep_${it.id}" }) { episode ->
                    val downloadItem = episodeDownloads[episode.id]
                    val isDownloaded = downloadItem?.status == DownloadStatus.COMPLETED
                    val isDownloading = downloadItem?.status == DownloadStatus.DOWNLOADING || downloadItem?.status == DownloadStatus.PENDING
                    val localPath = downloadItem?.outputUri ?: downloadItem?.outputDisplayPath

                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        MeemMobileEpisodeRowCard(
                            episode = episode,
                            fallbackImage = posterUrl,
                            isResumeEpisode = resumeEpisode?.id == episode.id,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            onClick = {
                                if (isDownloaded && localPath != null) {
                                    onPlayEpisodeLocal(episode, localPath)
                                } else {
                                    onPlayEpisode(episode, series.name)
                                }
                            },
                            onDownloadClick = {
                                if (!isDownloaded && !isDownloading) {
                                    onDownloadEpisode(episode)
                                }
                            }
                        )
                    }
                }
            }
        }

        // 5. SIMILAR CONTENT SHELF (More Like This)
        if (relatedSeries.isNotEmpty()) {
            item {
                MeemEditorialSectionHeader(
                    title = stringResource(R.string.detail_more_like_this),
                    horizontalPadding = 16.dp,
                    badge = "${relatedSeries.size}"
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        items(relatedSeries, key = { "portrait_rel_series_${it.id}" }) { related ->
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

@Composable
internal fun MeemMobileEpisodeRowCard(
    episode: Episode,
    fallbackImage: String?,
    isResumeEpisode: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit
) {
    val artworkUrl = remember(episode.coverUrl, fallbackImage) {
        episode.coverUrl?.takeIf { it.isNotBlank() } ?: fallbackImage?.takeIf { it.isNotBlank() }
    }
    val progress = remember(episode.watchProgress, episode.totalDuration) {
        if (episode.watchProgress > 0 && episode.totalDuration > 0) {
            (episode.watchProgress.toFloat() / episode.totalDuration.toFloat()).coerceIn(0f, 1f)
        } else 0f
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(
            width = if (isResumeEpisode) 1.5.dp else 1.dp,
            color = if (isResumeEpisode) AppColors.Brand.copy(alpha = 0.65f) else AppColors.Outline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 16:9 Thumbnail
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Surface)
                    .border(1.dp, AppColors.Outline, RoundedCornerShape(12.dp))
            ) {
                if (artworkUrl != null) {
                    SubcomposeAsyncImage(
                        model = artworkUrl,
                        contentDescription = episode.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.48f) }
                    )
                } else {
                    MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.48f)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AppColors.Canvas.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(AppColors.Canvas.copy(alpha = 0.72f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Play",
                            tint = if (isDownloaded) AppColors.Success else AppColors.Brand,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (!episode.duration.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(AppColors.Canvas.copy(alpha = 0.80f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = episode.duration!!,
                            color = AppColors.TextPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomStart)
                            .background(AppColors.Canvas.copy(alpha = 0.6f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .background(AppColors.Brand)
                        )
                    }
                }
            }

            // Episode Details
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InlineMetaPill(text = "EP ${episode.episodeNumber}", accent = true)
                    if (isResumeEpisode) {
                        InlineMetaPill(text = stringResource(R.string.generic_status_watching), accent = false)
                    }
                }

                val epFallbackTitle = stringResource(R.string.detail_episode_num, episode.episodeNumber)
                Text(
                    text = episode.title.ifBlank { epFallbackTitle },
                    color = AppColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (episode.watchProgress > 10000L) {
                    Text(
                        text = stringResource(R.string.detail_watched_until, formatPositionMs(episode.watchProgress)),
                        color = AppColors.TextTertiary,
                        fontSize = 10.5.sp
                    )
                }
            }

            // Download Action Pill
            Surface(
                onClick = onDownloadClick,
                shape = RoundedCornerShape(14.dp),
                color = when {
                    isDownloaded -> AppColors.Success.copy(alpha = 0.16f)
                    isDownloading -> AppColors.BrandMuted
                    else -> AppColors.Surface
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        isDownloaded -> AppColors.Success.copy(alpha = 0.55f)
                        isDownloading -> AppColors.Brand
                        else -> AppColors.Outline
                    }
                ),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    when {
                        isDownloaded -> Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Downloaded",
                            tint = AppColors.Success,
                            modifier = Modifier.size(18.dp)
                        )
                        isDownloading -> CircularProgressIndicator(
                            color = AppColors.Brand,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Episode",
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
