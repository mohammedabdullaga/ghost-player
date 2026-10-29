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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.cleanStreamName

@Composable
fun MobilePortraitMovieDetailScreen(
    movie: Movie,
    relatedMovies: List<Movie>,
    onBack: () -> Unit,
    onPlay: (Movie) -> Unit,
    onMovieClick: (Movie) -> Unit,
    onToggleFavorite: () -> Unit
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
                Text(
                    text = movie.genre?.uppercase() ?: "ACTION / DRAMA",
                    color = Color(0xFFFF6D00),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                // Clean Name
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
                                    text = "★ %.1f".format(movie.rating),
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
                        Text(yr, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                    }
                    if (!movie.duration.isNullOrBlank()) {
                        Text("•  ${movie.duration}", color = Color(0xFFA0A5B5), fontSize = 12.sp)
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
                        text = "تشغيل الآن",
                        icon = Icons.Default.PlayArrow,
                        onClick = { onPlay(movie) },
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(46.dp)
                            .background(Color(0x22FFFFFF), RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            imageVector = if (movie.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (movie.isFavorite) Color.Red else Color.White
                        )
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
                    if (!movie.director.isNullOrBlank()) {
                        Text(
                            text = "إخراج: ${movie.director}",
                            color = Color(0xFF8E95A5),
                            fontSize = 12.sp
                        )
                    }
                    if (!movie.cast.isNullOrBlank()) {
                        Text(
                            text = "بطولة: ${movie.cast}",
                            color = Color(0xFF8E95A5),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. SIMILAR CONTENT SHELF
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
