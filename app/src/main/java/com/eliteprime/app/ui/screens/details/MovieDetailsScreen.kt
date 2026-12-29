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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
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
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.domain.model.DownloadStatus
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.DetailTitleOrLogo
import com.eliteprime.app.ui.components.MeemEditorialSectionHeader
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.MobilePortraitMovieDetailScreen
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.util.formatPositionMs
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@Composable
fun MovieDetailsScreen(
    onBack: () -> Unit,
    onPlay: (Movie) -> Unit,
    onMovieClick: (Movie) -> Unit = {},
    onPlayLocal: (Long, String, String) -> Unit = { _, _, _ -> },
    viewModel: MovieDetailViewModel = hiltViewModel()
) {
    val movieState by viewModel.movie.collectAsState()
    val movie = movieState
    val tmdbLogoUrl by viewModel.tmdbLogoUrl.collectAsState()
    val relatedMovies by viewModel.relatedMovies.collectAsState()
    val downloadItem by viewModel.downloadItem.collectAsState()
    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    if (isPortrait && movie != null) {
        MobilePortraitMovieDetailScreen(
            movie = movie,
            tmdbLogoUrl = tmdbLogoUrl,
            relatedMovies = relatedMovies,
            downloadItem = downloadItem,
            onBack = onBack,
            onPlay = onPlay,
            onPlayLocal = onPlayLocal,
            onDownload = { viewModel.downloadMovie() },
            onMovieClick = onMovieClick,
            onToggleFavorite = { viewModel.toggleFavorite() }
        )
        return
    }

    val playButtonFocusRequester = remember { FocusRequester() }
    val scrollState = rememberLazyListState()
    var heroHasFocus by remember { mutableStateOf(false) }

    LaunchedEffect(movie?.id) {
        if (movie != null) {
            scrollState.scrollToItem(0, 0)
            if (isTv) {
                delay(150)
                runCatching { playButtonFocusRequester.requestFocus() }
            }
        }
    }

    LaunchedEffect(heroHasFocus) {
        if (heroHasFocus) {
            withFrameNanos { }
            if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                scrollState.animateScrollToItem(0, 0)
            }
        }
    }

    if (movie == null) {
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

    val isDownloaded = downloadItem?.status == DownloadStatus.COMPLETED
    val isDownloading = downloadItem?.status == DownloadStatus.DOWNLOADING || downloadItem?.status == DownloadStatus.PENDING
    val localPath = downloadItem?.outputUri ?: downloadItem?.outputDisplayPath

    val creditItems = listOfNotNull(
        movie.director?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_director) to it },
        movie.cast?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_cast) to it },
        movie.genre?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_genre) to it },
        movie.duration?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_duration) to it }
    )

    LazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
            .safeDrawingPadding(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // ITEM 0: ASYMMETRIC SPLIT EDITORIAL MOVIE SHOWCASE STAGE
        item(key = "mobile_land_movie_hero_${movie.id}") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .onFocusChanged { heroHasFocus = it.hasFocus },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Bar: Back Pill + Movie Tag + Favorite Pill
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
                        onClick = { viewModel.toggleFavorite() },
                        shape = RoundedCornerShape(14.dp),
                        color = if (movie.isFavorite) AppColors.Live.copy(alpha = 0.16f) else AppColors.CanvasElevated,
                        border = BorderStroke(
                            1.dp,
                            if (movie.isFavorite) AppColors.Live.copy(alpha = 0.6f) else AppColors.Outline
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (movie.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null,
                                tint = if (movie.isFavorite) AppColors.Live else AppColors.TextPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = stringResource(if (movie.isFavorite) R.string.fav_remove else R.string.fav_add),
                                color = AppColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Editorial Showcase Stage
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
                                modifier = Modifier.size(148.dp, 208.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(134.dp, 196.dp)
                                        .offset(x = (-5).dp, y = 4.dp)
                                        .rotate(-4f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(AppColors.SurfaceEmphasis)
                                        .border(1.dp, AppColors.Brand.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
                                )

                                Surface(
                                    modifier = Modifier
                                        .size(134.dp, 196.dp)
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
                                            text = (movie.genre?.takeIf { it.isNotBlank() } ?: stringResource(R.string.generic_movie)).uppercase(),
                                            color = AppColors.Brand,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                        )
                                    }

                                    if (movie.rating > 0) {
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
                                                    text = String.format(java.util.Locale.US, "%.1f", movie.rating),
                                                    color = AppColors.TextPrimary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    InlineMetaPill(text = qualityTag)
                                    if (languageTag != null) InlineMetaPill(text = languageTag, accent = true)
                                    if (yearTag != null) {
                                        Text(yearTag, color = AppColors.TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (!movie.duration.isNullOrBlank()) {
                                        Text("• ${movie.duration}", color = AppColors.TextSecondary, fontSize = 11.5.sp)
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

                                if (!movie.plot.isNullOrBlank()) {
                                    Text(
                                        text = movie.plot!!,
                                        color = AppColors.TextSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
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
                                        modifier = Modifier
                                            .focusRequester(playButtonFocusRequester)
                                            .height(44.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isDownloaded) AppColors.Success else AppColors.Brand,
                                            contentColor = AppColors.Canvas
                                        ),
                                        shape = RoundedCornerShape(18.dp),
                                        contentPadding = PaddingValues(horizontal = 20.dp)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(19.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = when {
                                                isDownloaded -> stringResource(R.string.detail_play_downloaded)
                                                movie.watchProgress > 10000L -> stringResource(
                                                    R.string.detail_continue_at,
                                                    formatPositionMs(movie.watchProgress)
                                                )
                                                else -> stringResource(R.string.action_play_now)
                                            },
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp,
                                            maxLines = 1
                                        )
                                    }

                                    Surface(
                                        onClick = { if (!isDownloaded && !isDownloading) viewModel.downloadMovie() },
                                        shape = RoundedCornerShape(18.dp),
                                        color = when {
                                            isDownloaded -> AppColors.Success.copy(alpha = 0.16f)
                                            isDownloading -> AppColors.BrandMuted
                                            else -> AppColors.Surface
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            when {
                                                isDownloaded -> AppColors.Success.copy(alpha = 0.6f)
                                                isDownloading -> AppColors.Brand
                                                else -> AppColors.Outline
                                            }
                                        ),
                                        modifier = Modifier.height(44.dp)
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
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.detail_downloading),
                                                        color = AppColors.Brand,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                isDownloaded -> {
                                                    Icon(Icons.Default.CheckCircle, null, tint = AppColors.Success, modifier = Modifier.size(17.dp))
                                                    Text(
                                                        text = stringResource(R.string.detail_downloaded),
                                                        color = AppColors.Success,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                else -> {
                                                    Icon(Icons.Default.Download, null, tint = AppColors.TextPrimary, modifier = Modifier.size(17.dp))
                                                    Text(
                                                        text = stringResource(R.string.detail_download),
                                                        color = AppColors.TextPrimary,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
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
            }
        }

        // ITEM 1: CREDITS & PRODUCTION METADATA STRIP
        if (creditItems.isNotEmpty()) {
            item(key = "mobile_land_movie_credits_${movie.id}") {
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

        // ITEM 2: MORE LIKE THIS SHELF
        if (relatedMovies.isNotEmpty()) {
            item(key = "mobile_land_movie_related_${movie.id}") {
                MeemEditorialSectionHeader(
                    title = stringResource(R.string.detail_more_like_this),
                    horizontalPadding = 24.dp,
                    badge = "${relatedMovies.size}"
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 6.dp)
                    ) {
                        items(relatedMovies, key = { "land_rel_movie_${it.id}" }) { related ->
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
