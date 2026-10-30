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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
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
import com.eliteprime.app.ui.screens.details.SeasonWithEpisodes
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.screens.cleanStreamName

@Composable
fun MobilePortraitSeriesDetailScreen(
    series: Series,
    seasons: List<SeasonWithEpisodes> = emptyList(),
    selectedSeason: SeasonWithEpisodes? = null,
    resumeEpisode: Episode?,
    relatedSeries: List<Series>,
    onBack: () -> Unit,
    onPlayEpisode: (Episode, String) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectSeason: (SeasonWithEpisodes) -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14)),
        contentPadding = PaddingValues(bottom = 80.dp)
    ) {
        // 1. FULL-WIDTH TOP BACKDROP BANNER
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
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
                                    Color(0x990B0E14),
                                    Color.Transparent,
                                    Color(0xCC0B0E14),
                                    Color(0xFF0B0E14)
                                )
                            )
                        )
                )

                // Back Button Overlay
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(16.dp)
                        .background(Color(0x66000000), CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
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
                // Genre Accent
                series.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                    Text(
                        text = genre.uppercase(),
                        color = Color(0xFFFF6D00),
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
                            color = Color(0xFF00D2C4).copy(alpha = 0.2f),
                            shape = RoundedCornerShape(5.dp),
                            border = BorderStroke(1.dp, Color(0xFF00D2C4)),
                            modifier = Modifier.height(20.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "★ %.1f".format(series.rating),
                                    color = Color(0xFF00D2C4),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Surface(
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.height(20.dp)
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "FHD",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    series.releaseDate?.take(4)?.let { yr ->
                        Text(yr, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                    }
                }

                // Action Buttons Row (Full Width)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NeonPrimaryTvButton(
                        text = if (resumeEpisode != null) "متابعة الحلقة ${resumeEpisode.episodeNumber}" else "عرض الحلقة 1",
                        icon = Icons.Default.PlayArrow,
                        onClick = {
                            resumeEpisode?.let { ep ->
                                onPlayEpisode(ep, series.name)
                            } ?: selectedSeason?.episodes?.firstOrNull()?.let { ep ->
                                onPlayEpisode(ep, series.name)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(46.dp)
                            .background(Color(0x22FFFFFF), RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            imageVector = if (series.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (series.isFavorite) Color.Red else Color.White
                        )
                    }
                }

                // Plot Summary
                if (!series.plot.isNullOrBlank()) {
                    Text(
                        text = series.plot!!,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color(0xFFC0C4CC),
                            lineHeight = 20.sp
                        )
                    )
                }

                // Director & Cast
                if (!series.director.isNullOrBlank() || !series.cast.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (!series.director.isNullOrBlank()) {
                        Text(
                            text = "إخراج: ${series.director}",
                            color = Color(0xFF8E95A5),
                            fontSize = 12.sp
                        )
                    }
                    if (!series.cast.isNullOrBlank()) {
                        Text(
                            text = "بطولة: ${series.cast}",
                            color = Color(0xFF8E95A5),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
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
                        .padding(top = 16.dp)
                ) {
                    Text(
                        text = "المواسم والحلقات",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, bottom = 8.dp)
                    )

                    // Seasons Horizontal Tabs
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        items(seasons) { seasonWithEps ->
                            val isSelected = selectedSeason?.season?.id == seasonWithEps.season.id
                            Surface(
                                onClick = { onSelectSeason(seasonWithEps) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) Color(0xFF00E5FF).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.15f)
                                )
                            ) {
                                Text(
                                    text = seasonWithEps.season.name,
                                    color = if (isSelected) Color(0xFF00E5FF) else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Episodes Horizontal Carousel
                    selectedSeason?.episodes?.let { episodes ->
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp)
                        ) {
                            items(episodes) { episode ->
                                MobileEpisodeCardItem(
                                    episode = episode,
                                    onClick = { onPlayEpisode(episode, series.name) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. SIMILAR CONTENT SHELF
        if (relatedSeries.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    Text(
                        text = stringResource(R.string.detail_more_like_this).uppercase(),
                        color = Color.White.copy(alpha = 0.6f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(start = 20.dp, bottom = 12.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        items(relatedSeries) { related ->
                            MobilePosterCardWithTag(
                                title = cleanStreamName(related.name),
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
private fun MobileEpisodeCardItem(episode: Episode, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1E2430))
        ) {
            AsyncImage(
                model = episode.coverUrl,
                contentDescription = episode.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "الحلقة ${episode.episodeNumber}",
            color = Color(0xFF00E5FF),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = episode.title.ifBlank { "الحلقة ${episode.episodeNumber}" },
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
