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
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.domain.model.DownloadItem
import com.eliteprime.app.domain.model.DownloadStatus
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.util.formatPositionMs

@Composable
fun MobilePortraitMovieDetailScreen(
    movie: Movie,
    tmdbLogoUrl: String? = null,
    relatedMovies: List<Movie>,
    downloadItem: DownloadItem? = null,
    onBack: () -> Unit,
    onPlay: (Movie) -> Unit,
    onPlayLocal: (Long, String, String) -> Unit = { _, _, _ -> },
    onDownload: () -> Unit = {},
    onMovieClick: (Movie) -> Unit,
    onToggleFavorite: () -> Unit
) {
    val isDownloaded = downloadItem?.status == DownloadStatus.COMPLETED
    val isDownloading = downloadItem?.status == DownloadStatus.DOWNLOADING || downloadItem?.status == DownloadStatus.PENDING
    val localPath = downloadItem?.outputUri ?: downloadItem?.outputDisplayPath

    val cleanTitle = remember(movie.name) { resolveCardDisplayTitle(movie.name) }
    val qualityTag = remember(movie.name) { extractQualityTag(movie.name) ?: "HD" }
    val languageTag = remember(movie.name) { extractLanguageTag(movie.name) }
    val yearTag = remember(movie.releaseDate) { movie.releaseDate?.take(4)?.takeIf { it.length == 4 } }
    val posterUrl = remember(movie.streamIcon, movie.backdropUrl) {
        movie.streamIcon?.takeIf { it.isNotBlank() } ?: movie.backdropUrl?.takeIf { it.isNotBlank() }
    }
    val backdropUrl = remember(movie.backdropUrl, movie.streamIcon) {
        movie.backdropUrl?.takeIf { it.isNotBlank() } ?: movie.streamIcon?.takeIf { it.isNotBlank() }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                        text = stringResource(R.string.nav_movies).uppercase(),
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
                    color = if (movie.isFavorite) AppColors.Live.copy(alpha = 0.16f) else AppColors.CanvasElevated,
                    border = BorderStroke(
                        1.dp,
                        if (movie.isFavorite) AppColors.Live.copy(alpha = 0.6f) else AppColors.Outline
                    )
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (movie.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (movie.isFavorite) AppColors.Live else AppColors.TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // 2. GHOST EDITORIAL PORTRAIT SHOWCASE STAGE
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

                            // Structured Metadata Rail
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                movie.genre?.takeIf { it.isNotBlank() }?.let { genre ->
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
                                    if (movie.rating > 0) {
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
                                                    text = String.format(java.util.Locale.US, "%.1f", movie.rating),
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

                                val metaLine = listOfNotNull(
                                    yearTag,
                                    movie.duration?.takeIf { it.isNotBlank() }
                                ).joinToString("  •  ")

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

                        // Resume Progress Bar if partially watched
                        if (movie.watchProgress > 10000L && movie.totalDuration > 0L) {
                            val progress = (movie.watchProgress.toFloat() / movie.totalDuration.toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(AppColors.SurfaceEmphasis)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(progress)
                                            .fillMaxHeight()
                                            .background(AppColors.Brand)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.detail_watched_until, formatPositionMs(movie.watchProgress)),
                                    color = AppColors.TextTertiary,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        // Unified Pill CTA Bar (Play/Resume + Download)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (isDownloaded && localPath != null) {
                                        onPlayLocal(movie.id, localPath, movie.name)
                                    } else {
                                        onPlay(movie)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDownloaded) AppColors.Success else AppColors.Brand,
                                    contentColor = AppColors.Canvas
                                ),
                                shape = RoundedCornerShape(18.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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
                                        movie.watchProgress > 10000 -> stringResource(
                                            R.string.detail_continue_at,
                                            formatPositionMs(movie.watchProgress)
                                        )
                                        else -> stringResource(R.string.action_play_now)
                                    },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                onClick = {
                                    if (!isDownloaded && !isDownloading) onDownload()
                                },
                                shape = RoundedCornerShape(18.dp),
                                color = when {
                                    isDownloaded -> AppColors.Success.copy(alpha = 0.16f)
                                    isDownloading -> AppColors.BrandMuted
                                    else -> AppColors.Surface
                                },
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isDownloaded -> AppColors.Success.copy(alpha = 0.65f)
                                        isDownloading -> AppColors.Brand
                                        else -> AppColors.Outline
                                    }
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    when {
                                        isDownloading -> {
                                            CircularProgressIndicator(
                                                color = AppColors.Brand,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.detail_downloading),
                                                color = AppColors.Brand,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                        isDownloaded -> {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = AppColors.Success,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.detail_downloaded),
                                                color = AppColors.Success,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                        else -> {
                                            Icon(
                                                imageVector = Icons.Default.Download,
                                                contentDescription = stringResource(R.string.detail_download),
                                                tint = AppColors.TextPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.detail_download),
                                                color = AppColors.TextPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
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

        // 3. STORY & CREDITS EDITORIAL CARD
        if (!movie.plot.isNullOrBlank() || !movie.director.isNullOrBlank() || !movie.cast.isNullOrBlank()) {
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
                        if (!movie.plot.isNullOrBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.detail_story).uppercase(),
                                    color = AppColors.TextTertiary,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = movie.plot!!,
                                    color = AppColors.TextSecondary,
                                    fontSize = 13.5.sp,
                                    lineHeight = 21.sp
                                )
                            }
                        }

                        if (!movie.director.isNullOrBlank() || !movie.cast.isNullOrBlank()) {
                            if (!movie.plot.isNullOrBlank()) {
                                HorizontalDivider(color = AppColors.Outline)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!movie.director.isNullOrBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = stringResource(R.string.detail_director_prefix),
                                            color = AppColors.TextTertiary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = movie.director!!,
                                            color = AppColors.TextPrimary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                if (!movie.cast.isNullOrBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = stringResource(R.string.detail_cast_prefix),
                                            color = AppColors.TextTertiary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = movie.cast!!,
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

        // 4. SIMILAR CONTENT SHELF (More Like This)
        if (relatedMovies.isNotEmpty()) {
            item {
                MeemEditorialSectionHeader(
                    title = stringResource(R.string.detail_more_like_this),
                    horizontalPadding = 16.dp,
                    badge = "${relatedMovies.size}"
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        items(relatedMovies, key = { "portrait_rel_movie_${it.id}" }) { related ->
                            MobilePosterCardWithTag(
                                title = related.name,
                                posterUrl = related.streamIcon ?: related.backdropUrl,
                                rating = if (related.rating > 0) String.format(java.util.Locale.US, "%.1f", related.rating) else null,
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
