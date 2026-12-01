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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.PlayArrow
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
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.cleanStreamName

@Composable
fun MobileDetailScreen(
    item: StreamDetailItem,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onEpisodes: (Episode) -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14)),
        contentPadding = PaddingValues(bottom = 80.dp) // Leave padding for the Bottom Bar
    ) {
        // A. FULL-BLEED POSTER BACKDROP (TOP 45%)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp) // Spacious immersive movie key visual
            ) {
                AsyncImage(
                    model = item.backdropUrl ?: item.posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Immersive Shadows Fading Poster into Screen Dark Background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x880B0E14), // top fade
                                    Color.Transparent,
                                    Color(0xFF0B0E14)  // seamless bottom fade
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
                Text(
                    text = item.genre?.uppercase() ?: "ACTION / DRAMA",
                    color = Color(0xFFFF5722), // Energetic Orange
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                // Clean Film/Show Title
                Text(
                    text = cleanStreamName(item.name),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                )

                // Info Chips
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!item.rating.isNullOrBlank() && item.rating != "0.0") {
                        RatingBadgeMobile(rating = item.rating)
                    }
                    QualityBadgeMobile(text = item.quality ?: "FHD")
                    if (!item.year.isNullOrBlank()) {
                        Text(item.year!!, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                    }
                    if (!item.duration.isNullOrBlank()) {
                        Text(item.duration!!, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                    }
                }

                // Dynamic Call to Actions (Horizontal Flow)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NeonPrimaryTvButton(
                        text = stringResource(R.string.action_play_now),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onPlay,
                        modifier = Modifier.weight(1f) // Expands buttons side-by-side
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
                                imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = if (item.isFavorite) Color.Red else Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Brief Summary
                if (!item.plot.isNullOrBlank()) {
                    Text(
                        text = item.plot!!,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color(0xFFC0C4CC),
                            lineHeight = 20.sp
                        )
                    )
                }

                // Director & Cast Stack
                if (!item.director.isNullOrBlank() || !item.cast.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        if (!item.director.isNullOrBlank()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.detail_director_label), color = Color(0x8AFFFFFF), fontSize = 11.sp)
                                Text(item.director!!, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (!item.cast.isNullOrBlank()) {
                            Column(modifier = Modifier.weight(2f)) {
                                Text(stringResource(R.string.detail_cast_label), color = Color(0x8AFFFFFF), fontSize = 11.sp)
                                Text(item.cast!!, color = Color.White, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // C. EPISODE LIST OR RECOMMENDED SERIES SECTION
        if (item.isSeries && item.episodes.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 16.dp)) {
                    Text(
                        text = stringResource(R.string.detail_episodes_upper).uppercase(),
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
                        items(item.episodes) { episode ->
                            MobileEpisodeCard(episode = episode, onClick = { onEpisodes(episode) })
                        }
                    }
                }
            }
        } else if (item.recommended.isNotEmpty()) {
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
                        items(item.recommended) { related ->
                            MobilePosterCardWithTag(
                                title = related.name,
                                posterUrl = related.streamIcon ?: related.backdropUrl,
                                rating = if (related.rating > 0) "%.1f".format(related.rating) else null,
                                year = related.releaseDate?.take(4),
                                onClick = {}
                            )
                        }
                    }
                }
            }
        }
    }
}

// Unified Stream Detail Item Model for Mobile Detail Screen
data class StreamDetailItem(
    val id: Long,
    val name: String,
    val plot: String?,
    val backdropUrl: String?,
    val posterUrl: String?,
    val genre: String?,
    val rating: String?,
    val year: String?,
    val duration: String?,
    val quality: String?,
    val director: String?,
    val cast: String?,
    val isFavorite: Boolean,
    val isSeries: Boolean,
    val episodes: List<Episode> = emptyList(),
    val recommended: List<Movie> = emptyList()
)

@Composable
private fun RatingBadgeMobile(rating: String) {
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
                text = rating,
                color = Color(0xFF00D2C4),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun QualityBadgeMobile(text: String) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier.height(20.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MobileEpisodeCard(episode: Episode, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(140.dp)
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
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.detail_episode_num, episode.episodeNumber),
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
