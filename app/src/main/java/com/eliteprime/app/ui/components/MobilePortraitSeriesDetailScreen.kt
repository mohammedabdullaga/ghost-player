package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.domain.model.DownloadItem
import com.eliteprime.app.domain.model.DownloadStatus
import com.eliteprime.app.ui.screens.details.SeasonWithEpisodes
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.util.formatPositionMs

@Composable
fun MobilePortraitSeriesDetailScreen(
    series: Series,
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
    val cyanAccent = Color(0xFF00E5FF)
    val darkBg = Color(0xFF090D14)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(darkBg),
        contentPadding = PaddingValues(bottom = 90.dp)
    ) {
        // 1. FULL-WIDTH TOP BACKDROP BANNER WITH OVERLAYS
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(390.dp)
            ) {
                AsyncImage(
                    model = series.backdropUrl ?: series.cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Cinematic Multi-Gradient Shading
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xB3000000),
                                    Color.Transparent,
                                    Color(0x99090D14),
                                    darkBg
                                )
                            )
                        )
                )

                // Top Navigation Bar (Back & Favorite)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color(0x66000000), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color(0x66000000), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (series.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (series.isFavorite) Color(0xFFFF334B) else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // 2. DETAILS & METADATA SECTION
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Genre Accent Tag
                series.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                    Text(
                        text = genre.uppercase(),
                        color = cyanAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                // Clean Name
                Text(
                    text = cleanStreamName(series.name),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )

                // Badges Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (series.rating > 0) {
                        Surface(
                            color = cyanAccent.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(5.dp),
                            border = BorderStroke(1.dp, cyanAccent.copy(alpha = 0.5f)),
                            modifier = Modifier.height(22.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "★ %.1f".format(series.rating),
                                    color = cyanAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Surface(
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier.height(22.dp)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "FHD",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    series.releaseDate?.take(4)?.let { yr ->
                        Text(yr, color = Color(0xFFA0A5B5), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    if (seasons.isNotEmpty()) {
                        Text(stringResource(R.string.detail_seasons_count, seasons.size), color = Color(0xFFA0A5B5), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Action Buttons Row (Play / Resume + Favorite)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val targetEpisode = resumeEpisode ?: selectedSeason?.episodes?.firstOrNull() ?: seasons.firstOrNull()?.episodes?.firstOrNull()
                    val targetDownload = targetEpisode?.let { episodeDownloads[it.id] }
                    val isTargetDownloaded = targetDownload?.status == DownloadStatus.COMPLETED
                    val targetLocalPath = targetDownload?.outputUri ?: targetDownload?.outputDisplayPath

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
                            containerColor = if (isTargetDownloaded) Color(0xFF00E676) else cyanAccent,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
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
                                resumeEpisode != null -> stringResource(R.string.detail_continue_episode, resumeEpisode.episodeNumber)
                                selectedSeason != null -> stringResource(R.string.detail_play_episode_1)
                                else -> stringResource(R.string.action_play_now)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Plot Summary
                if (!series.plot.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.detail_story),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = series.plot!!,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color(0xFFB0B7C6),
                            lineHeight = 22.sp,
                            fontSize = 13.5.sp
                        )
                    )
                }

                // Director & Cast
                if (!series.director.isNullOrBlank() || !series.cast.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = Color(0x0FFFFFFF),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!series.director.isNullOrBlank()) {
                                Row {
                                    Text(
                                        text = stringResource(R.string.detail_director_prefix),
                                        color = Color(0xFFA0A5B5),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = series.director!!,
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            if (!series.cast.isNullOrBlank()) {
                                Row {
                                    Text(
                                        text = stringResource(R.string.detail_cast_prefix),
                                        color = Color(0xFFA0A5B5),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = series.cast!!,
                                        color = Color.White,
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

        // 3. SEASON SELECTOR & EPISODES SECTION
        if (seasons.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 22.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.detail_seasons_episodes),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        selectedSeason?.let { s ->
                            Text(
                                text = stringResource(R.string.detail_episodes_count, s.episodes.size),
                                color = cyanAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Seasons Horizontal Tabs
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        items(seasons) { seasonWithEps ->
                            val isSelected = selectedSeason?.season?.id == seasonWithEps.season.id
                            Surface(
                                onClick = { onSelectSeason(seasonWithEps) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) cyanAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) cyanAccent else Color.White.copy(alpha = 0.12f)
                                )
                            ) {
                                Text(
                                    text = seasonWithEps.season.name,
                                    color = if (isSelected) cyanAccent else Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Episodes List (Vertical Cards for rich details)
            selectedSeason?.episodes?.let { episodes ->
                items(episodes, key = { "ep_${it.id}" }) { episode ->
                    val downloadItem = episodeDownloads[episode.id]
                    val isDownloaded = downloadItem?.status == DownloadStatus.COMPLETED
                    val isDownloading = downloadItem?.status == DownloadStatus.DOWNLOADING || downloadItem?.status == DownloadStatus.PENDING
                    val localPath = downloadItem?.outputUri ?: downloadItem?.outputDisplayPath

                    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 5.dp)) {
                        MobileEpisodeRowItem(
                            episode = episode,
                            seriesName = series.name,
                            seriesCover = series.cover,
                            isDownloaded = isDownloaded,
                            isDownloading = isDownloading,
                            cyanAccent = cyanAccent,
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

        // 4. SIMILAR CONTENT SHELF (More Like This)
        if (relatedSeries.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 22.dp)) {
                    Text(
                        text = stringResource(R.string.detail_more_like_this).uppercase(),
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
                    ) {
                        items(relatedSeries) { related ->
                            MobilePosterCardWithTag(
                                title = related.name,
                                posterUrl = related.cover ?: related.backdropUrl,
                                rating = if (related.rating > 0) "%.1f".format(related.rating) else null,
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
private fun MobileEpisodeRowItem(
    episode: Episode,
    seriesName: String,
    seriesCover: String?,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    cyanAccent: Color,
    onClick: () -> Unit,
    onDownloadClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0x99121824),
        border = BorderStroke(1.dp, Color(0x1FFFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail with Play overlay and duration
            Box(
                modifier = Modifier
                    .width(115.dp)
                    .height(68.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1E2430))
            ) {
                AsyncImage(
                    model = episode.coverUrl ?: seriesCover,
                    contentDescription = episode.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.3f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = if (isDownloaded) Color(0xFF00E676) else cyanAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }

                if (!episode.duration.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = episode.duration!!,
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Watch progress indicator
                if (episode.watchProgress > 0 && episode.totalDuration > 0) {
                    val progress = (episode.watchProgress.toFloat() / episode.totalDuration.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter),
                        color = cyanAccent,
                        trackColor = Color.Transparent
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Episode Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val epTitle = stringResource(R.string.detail_episode_num, episode.episodeNumber)
                Text(
                    text = epTitle,
                    color = cyanAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = episode.title.ifBlank { epTitle },
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (episode.watchProgress > 10000) {
                    Text(
                        text = stringResource(R.string.detail_watched_until, formatPositionMs(episode.watchProgress)),
                        color = Color(0xFFA0A5B5),
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Download Action Button
            IconButton(
                onClick = onDownloadClick,
                modifier = Modifier
                    .size(38.dp)
                    .background(
                        when {
                            isDownloaded -> Color(0x2200E676)
                            isDownloading -> Color(0x2200E5FF)
                            else -> Color(0x14FFFFFF)
                        },
                        CircleShape
                    )
            ) {
                when {
                    isDownloaded -> {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Downloaded",
                            tint = Color(0xFF00E676),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    isDownloading -> {
                        CircularProgressIndicator(
                            color = cyanAccent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Episode",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
