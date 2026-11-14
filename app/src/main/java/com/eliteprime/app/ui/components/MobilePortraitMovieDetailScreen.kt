package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.domain.model.DownloadItem
import com.eliteprime.app.domain.model.DownloadStatus
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.util.formatPositionMs

@Composable
fun MobilePortraitMovieDetailScreen(
    movie: Movie,
    relatedMovies: List<Movie>,
    downloadItem: DownloadItem? = null,
    onBack: () -> Unit,
    onPlay: (Movie) -> Unit,
    onPlayLocal: (Long, String, String) -> Unit = { _, _, _ -> },
    onDownload: () -> Unit = {},
    onMovieClick: (Movie) -> Unit,
    onToggleFavorite: () -> Unit
) {
    val cyanAccent = Color(0xFF00E5FF)
    val darkBg = Color(0xFF090D14)
    val isDownloaded = downloadItem?.status == DownloadStatus.COMPLETED
    val isDownloading = downloadItem?.status == DownloadStatus.DOWNLOADING || downloadItem?.status == DownloadStatus.PENDING
    val localPath = downloadItem?.outputUri ?: downloadItem?.outputDisplayPath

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
                    model = movie.backdropUrl ?: movie.streamIcon,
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
                            imageVector = if (movie.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (movie.isFavorite) Color(0xFFFF334B) else Color.White,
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
                movie.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                    Text(
                        text = genre.uppercase(),
                        color = cyanAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }

                // Clean Movie Name
                Text(
                    text = cleanStreamName(movie.name),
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
                    if (movie.rating > 0) {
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
                                    text = "★ %.1f".format(movie.rating),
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
                                text = if (movie.name.contains("4K", ignoreCase = true)) "4K" else "FHD",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    movie.releaseDate?.take(4)?.let { yr ->
                        Text(yr, color = Color(0xFFA0A5B5), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    if (!movie.duration.isNullOrBlank()) {
                        Text("•  ${movie.duration}", color = Color(0xFFA0A5B5), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Action Buttons Row (Play, Download, Favorite)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Play Button
                    Button(
                        onClick = {
                            if (isDownloaded && localPath != null) {
                                onPlayLocal(movie.id, localPath, movie.name)
                            } else {
                                onPlay(movie)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDownloaded) Color(0xFF00E676) else cyanAccent,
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
                                isDownloaded -> stringResource(R.string.detail_play_downloaded)
                                movie.watchProgress > 10000 -> stringResource(R.string.detail_continue_at, formatPositionMs(movie.watchProgress))
                                else -> stringResource(R.string.action_play_now)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            maxLines = 1
                        )
                    }

                    // Download Button
                    Surface(
                        onClick = {
                            if (!isDownloaded && !isDownloading) {
                                onDownload()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = when {
                            isDownloaded -> Color(0x2200E676)
                            isDownloading -> Color(0x2200E5FF)
                            else -> Color(0x1AFFFFFF)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isDownloaded -> Color(0xFF00E676)
                                isDownloading -> cyanAccent
                                else -> Color(0x33FFFFFF)
                            }
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .padding(horizontal = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    color = cyanAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.detail_downloading),
                                    color = cyanAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            } else if (isDownloaded) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Downloaded",
                                    tint = Color(0xFF00E676),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.detail_downloaded),
                                    color = Color(0xFF00E676),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "Download",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.detail_download),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Plot Summary
                if (!movie.plot.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.detail_story),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = movie.plot!!,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color(0xFFB0B7C6),
                            lineHeight = 22.sp,
                            fontSize = 13.5.sp
                        )
                    )
                }

                // Director & Cast
                if (!movie.director.isNullOrBlank() || !movie.cast.isNullOrBlank()) {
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
                            if (!movie.director.isNullOrBlank()) {
                                Row {
                                    Text(
                                        text = stringResource(R.string.detail_director_prefix),
                                        color = Color(0xFFA0A5B5),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = movie.director!!,
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                            if (!movie.cast.isNullOrBlank()) {
                                Row {
                                    Text(
                                        text = stringResource(R.string.detail_cast_prefix),
                                        color = Color(0xFFA0A5B5),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = movie.cast!!,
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

        // 3. SIMILAR CONTENT SHELF (More Like This)
        if (relatedMovies.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 20.dp)) {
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
                        items(relatedMovies) { related ->
                            MobilePosterCardWithTag(
                                title = related.name,
                                posterUrl = related.streamIcon ?: related.backdropUrl,
                                rating = if (related.rating > 0) "%.1f".format(related.rating) else null,
                                year = related.releaseDate?.take(4),
                                onClick = { onMovieClick(related) }
                            )
                        }
                    }
                }
            }
        }
    }
}
