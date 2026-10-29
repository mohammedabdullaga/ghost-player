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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.cleanStreamName

@Composable
fun MobileMovieDetailStackedScreen(
    movie: Movie,
    relatedMovies: List<Movie>,
    onBack: () -> Unit,
    onPlay: (Movie) -> Unit,
    onMovieClick: (Movie) -> Unit,
    onToggleFavorite: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // A. FULL-BLEED POSTER BACKDROP (TOP 45% / 340.dp)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    SubcomposeAsyncImage(
                        model = movie.backdropUrl ?: movie.streamIcon,
                        contentDescription = movie.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { ShimmerBox(Modifier.fillMaxSize()) }
                    )

                    // Immersive Shadows Fading Poster into Screen Dark Background
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x880B0E14),
                                        Color.Transparent,
                                        Color(0xFF0B0E14)
                                    )
                                )
                            )
                    )

                    // Back Button (Top Left Overlay)
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .background(Color(0x660B0E14), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                }
            }

            // B. DETAILED METADATA STACK (VERTICAL FLOW)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Genre
                    movie.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                        Text(
                            text = genre.uppercase(),
                            color = Color(0xFFFF5722), // Energetic Orange
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    // Clean Title
                    Text(
                        text = cleanStreamName(movie.name),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    )

                    // Info Chips Row
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (movie.rating > 0) {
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
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color(0xFF00D2C4),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "%.1f".format(movie.rating),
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
                                    text = if (movie.name.contains("4K", ignoreCase = true)) "4K" else "FHD",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        movie.releaseDate?.take(4)?.let { yr ->
                            Text(text = yr, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                        }
                        if (!movie.duration.isNullOrBlank()) {
                            Text(text = movie.duration!!, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                        }
                    }

                    // Call To Action Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MobilePrimaryButton(
                            text = if (movie.watchProgress > 10000) "متابعة التشغيل" else "تشغيل الآن",
                            icon = Icons.Default.PlayArrow,
                            onClick = { onPlay(movie) },
                            modifier = Modifier.weight(1f)
                        )

                        Surface(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (movie.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (movie.isFavorite) Color.Red else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Plot Summary
                    if (!movie.plot.isNullOrBlank()) {
                        Text(
                            text = movie.plot!!,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color(0xFFC0C4CC),
                                lineHeight = 20.sp
                            )
                        )
                    }

                    // Director & Cast
                    if (!movie.director.isNullOrBlank() || !movie.cast.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            if (!movie.director.isNullOrBlank()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("المخرج", color = Color(0x8AFFFFFF), fontSize = 11.sp)
                                    Text(movie.director!!, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (!movie.cast.isNullOrBlank()) {
                                Column(modifier = Modifier.weight(2f)) {
                                    Text("طاقم العمل", color = Color(0x8AFFFFFF), fontSize = 11.sp)
                                    Text(movie.cast!!, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // C. RECOMMENDED MOVIES SHELF
            if (relatedMovies.isNotEmpty()) {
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
                            items(relatedMovies) { related ->
                                MobilePosterCardWithTag(
                                    title = cleanStreamName(related.name),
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
}

@Composable
fun MobileSeriesDetailStackedScreen(
    series: Series,
    resumeEpisode: Episode?,
    relatedSeries: List<Series>,
    onBack: () -> Unit,
    onPlayEpisode: (Episode, String) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onToggleFavorite: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            // A. FULL-BLEED BACKDROP (TOP 45% / 340.dp)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    SubcomposeAsyncImage(
                        model = series.backdropUrl ?: series.cover,
                        contentDescription = cleanStreamName(series.name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { ShimmerBox(Modifier.fillMaxSize()) }
                    )

                    // Immersive Shadows Fading Poster into Screen Dark Background
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x880B0E14),
                                        Color.Transparent,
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
                            .background(Color(0x660B0E14), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                }
            }

            // B. DETAILED METADATA STACK (VERTICAL FLOW)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    series.genre?.takeIf { it.isNotBlank() }?.let { genre ->
                        Text(
                            text = genre.uppercase(),
                            color = Color(0xFFFF5722),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }

                    Text(
                        text = cleanStreamName(series.name),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    )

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
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color(0xFF00D2C4),
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "%.1f".format(series.rating),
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
                            Text(text = yr, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MobilePrimaryButton(
                            text = if (resumeEpisode != null) "متابعة الحلقة ${resumeEpisode.episodeNumber}" else "عرض الحلقة 1",
                            icon = Icons.Default.PlayArrow,
                            onClick = {
                                resumeEpisode?.let { ep ->
                                    onPlayEpisode(ep, series.name)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        Surface(
                            onClick = onToggleFavorite,
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (series.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (series.isFavorite) Color.Red else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (!series.plot.isNullOrBlank()) {
                        Text(
                            text = series.plot!!,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color(0xFFC0C4CC),
                                lineHeight = 20.sp
                            )
                        )
                    }

                    if (!series.director.isNullOrBlank() || !series.cast.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            if (!series.director.isNullOrBlank()) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("المخرج", color = Color(0x8AFFFFFF), fontSize = 11.sp)
                                    Text(series.director!!, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (!series.cast.isNullOrBlank()) {
                                Column(modifier = Modifier.weight(2f)) {
                                    Text("طاقم العمل", color = Color(0x8AFFFFFF), fontSize = 11.sp)
                                    Text(series.cast!!, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // C. RECOMMENDED SERIES SHELF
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
}
