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
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.screens.cleanStreamName

@Composable
fun MobilePortraitDetailScreen(
    stream: StreamDetailItem,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onEpisodeClick: (Episode) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14)),
        contentPadding = PaddingValues(bottom = 80.dp) // Leave padding for the Bottom Bar
    ) {
        // 1. FULL-WIDTH TOP BACKDROP BANNER
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
            ) {
                AsyncImage(
                    model = stream.backdropUrl ?: stream.posterUrl,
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
                    text = stream.genre?.uppercase() ?: "ACTION / DRAMA",
                    color = Color(0xFFFF6D00),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                // Clean Name
                Text(
                    text = cleanStreamName(stream.name),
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
                    RatingBadgeMobile(rating = stream.rating ?: "6.0")
                    QualityBadgeMobile(text = stream.quality ?: "FHD")
                    if (!stream.year.isNullOrBlank()) {
                        Text(stream.year!!, color = Color(0xFFA0A5B5), fontSize = 12.sp)
                    }
                    if (!stream.duration.isNullOrBlank()) {
                        Text("•  ${stream.duration}", color = Color(0xFFA0A5B5), fontSize = 12.sp)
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
                        text = stringResource(R.string.action_play_now),
                        icon = Icons.Default.PlayArrow,
                        onClick = onPlay,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { /* Toggle Favorite */ },
                        modifier = Modifier
                            .size(46.dp)
                            .background(Color(0x22FFFFFF), RoundedCornerShape(8.dp))
                    ) {
                        Icon(Icons.Default.FavoriteBorder, "Favorite", tint = Color.White)
                    }
                }

                // Plot Summary
                if (!stream.plot.isNullOrBlank()) {
                    Text(
                        text = stream.plot!!,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color(0xFFC0C4CC),
                            lineHeight = 20.sp
                        )
                    )
                }

                // Director & Cast
                if (!stream.director.isNullOrBlank() || !stream.cast.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (!stream.director.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.detail_director_format, stream.director!!),
                            color = Color(0xFF8E95A5),
                            fontSize = 12.sp
                        )
                    }
                    if (!stream.cast.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.detail_cast_format, stream.cast!!),
                            color = Color(0xFF8E95A5),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. EPISODES (IF SERIES)
        if (stream.isSeries && stream.episodes.isNotEmpty()) {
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
                        items(stream.episodes) { episode ->
                            MobileEpisodeCardItem(episode = episode, onClick = { onEpisodeClick(episode) })
                        }
                    }
                }
            }
        }
    }
}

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
            Text(
                text = "★ $rating",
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
private fun MobileEpisodeCardItem(episode: Episode, onClick: () -> Unit) {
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
