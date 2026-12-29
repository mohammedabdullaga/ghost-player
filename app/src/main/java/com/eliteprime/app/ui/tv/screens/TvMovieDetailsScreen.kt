package com.eliteprime.app.ui.tv.screens

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.DetailTitleOrLogo
import com.eliteprime.app.ui.components.MeemEditorialSectionHeader
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.MobilePortraitMovieDetailScreen
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.screens.details.MovieDetailViewModel
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.core.NeonSecondaryTvButton
import com.eliteprime.app.util.formatPositionMs
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@Composable
fun TvMovieDetailsScreen(
    onBack: () -> Unit,
    onPlay: (Movie) -> Unit,
    onMovieClick: (Movie) -> Unit = {},
    viewModel: MovieDetailViewModel = hiltViewModel()
) {
    val movie by viewModel.movie.collectAsState()
    val tmdbLogoUrl by viewModel.tmdbLogoUrl.collectAsState()
    val relatedMovies by viewModel.relatedMovies.collectAsState()
    val downloadItem by viewModel.downloadItem.collectAsState()
    val playFocusRequester = remember { FocusRequester() }
    val scrollState = rememberLazyListState()
    var heroHasFocus by remember { mutableStateOf(false) }
    var screenHasFocus by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // Re-assert focus across the NavHost pop animation window when returning from PlayerScreen
    LaunchedEffect(movie?.id) {
        if (movie != null) {
            scrollState.scrollToItem(0, 0)
            val retryDelays = longArrayOf(60L, 140L, 260L, 400L, 540L)
            for (waitMs in retryDelays) {
                withFrameNanos { }
                delay(waitMs)
                if (!screenHasFocus) {
                    runCatching { playFocusRequester.requestFocus() }
                }
            }
        }
    }

    // Whenever D-pad focus returns from lower sections to the top Hero stage,
    // scroll cleanly back to (0, 0) so the top Hero card is NEVER cut off.
    LaunchedEffect(heroHasFocus) {
        if (heroHasFocus) {
            withFrameNanos { }
            if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                scrollState.animateScrollToItem(0, 0)
            }
        }
    }

    if (!isTv && isPortrait && movie != null) {
        MobilePortraitMovieDetailScreen(
            movie = movie!!,
            tmdbLogoUrl = tmdbLogoUrl,
            relatedMovies = relatedMovies,
            downloadItem = downloadItem,
            onBack = onBack,
            onPlay = onPlay,
            onDownload = { viewModel.downloadMovie() },
            onMovieClick = onMovieClick,
            onToggleFavorite = { viewModel.toggleFavorite() }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
            .onFocusChanged { screenHasFocus = it.hasFocus }
    ) {
        if (movie == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Brand, strokeWidth = 2.5.dp)
            }
        } else {
            val m = movie!!
            val cleanTitle = remember(m.name) { resolveCardDisplayTitle(m.name) }
            val qualityTag = remember(m.name) { extractQualityTag(m.name) ?: "HD" }
            val languageTag = remember(m.name) { extractLanguageTag(m.name) }
            val yearTag = remember(m.releaseDate) { m.releaseDate?.take(4)?.takeIf { it.length == 4 } }
            val posterUrl = remember(m.streamIcon, m.backdropUrl) {
                m.streamIcon?.takeIf { it.isNotBlank() } ?: m.backdropUrl?.takeIf { it.isNotBlank() }
            }
            val backdropUrl = remember(m.backdropUrl, m.streamIcon) {
                m.backdropUrl?.takeIf { it.isNotBlank() } ?: m.streamIcon?.takeIf { it.isNotBlank() }
            }
            val creditItems = listOfNotNull(
                m.director?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_director) to it },
                m.cast?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_cast) to it },
                m.genre?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_genre) to it },
                m.duration?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_duration) to it }
            )

            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 24.dp, bottom = 44.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // ITEM 0: ASYMMETRIC SPLIT EDITORIAL MOVIE SHOWCASE STAGE
                item(key = "movie_hero_${m.id}") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp)
                            .onFocusChanged { heroHasFocus = it.hasFocus },
                        shape = RoundedCornerShape(24.dp),
                        color = AppColors.CanvasElevated,
                        border = BorderStroke(1.dp, AppColors.Outline),
                        shadowElevation = 12.dp
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            // Subtle atmospheric wash from movie artwork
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

                            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                            val heroWashColors = listOf(
                                AppColors.CanvasElevated.copy(alpha = 0.72f),
                                AppColors.CanvasElevated.copy(alpha = 0.90f),
                                AppColors.CanvasElevated.copy(alpha = 0.97f)
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = if (isRtl) heroWashColors.reversed() else heroWashColors
                                        )
                                    )
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(32.dp)
                            ) {
                                // Start: Angled layered 2:3 framed poster showcase
                                Box(
                                    modifier = Modifier
                                        .width(196.dp)
                                        .height(276.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(176.dp, 260.dp)
                                            .offset(x = (-7).dp, y = 5.dp)
                                            .rotate(-4.2f)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(AppColors.SurfaceEmphasis)
                                            .border(
                                                1.dp,
                                                AppColors.Brand.copy(alpha = 0.32f),
                                                RoundedCornerShape(20.dp)
                                            )
                                    )

                                    Surface(
                                        modifier = Modifier
                                            .size(176.dp, 260.dp)
                                            .offset(x = 5.dp),
                                        shape = RoundedCornerShape(20.dp),
                                        color = AppColors.Surface,
                                        border = BorderStroke(1.5.dp, AppColors.Outline),
                                        shadowElevation = 14.dp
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

                                // End: Structured editorial metadata rail & pill actions
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // Top metadata pill strip
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = AppColors.BrandMuted,
                                            border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = (m.genre?.takeIf { it.isNotBlank() } ?: stringResource(R.string.nav_movies)).uppercase(),
                                                color = AppColors.Brand,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.8.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }

                                        if (m.rating > 0) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = AppColors.Surface,
                                                border = BorderStroke(1.dp, AppColors.Outline)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Star,
                                                        contentDescription = null,
                                                        tint = AppColors.Gold,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = String.format(java.util.Locale.US, "%.1f", m.rating),
                                                        color = AppColors.TextPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = AppColors.Surface,
                                            border = BorderStroke(1.dp, AppColors.Outline)
                                        ) {
                                            Text(
                                                text = qualityTag,
                                                color = AppColors.TextPrimary,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }

                                        if (languageTag != null) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = AppColors.BrandMuted,
                                                border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.35f))
                                            ) {
                                                Text(
                                                    text = languageTag,
                                                    color = AppColors.Brand,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }

                                        if (yearTag != null) {
                                            Text(
                                                text = yearTag,
                                                color = AppColors.TextSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        if (!m.duration.isNullOrBlank()) {
                                            Text(
                                                text = "• ${m.duration}",
                                                color = AppColors.TextSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    // TMDB Title Logo with crisp editorial title fallback
                                    DetailTitleOrLogo(
                                        title = cleanTitle,
                                        logoUrl = tmdbLogoUrl,
                                        logoMaxHeight = 68.dp,
                                        logoMaxWidth = 380.dp,
                                        fontSize = 28.sp,
                                        lineHeight = 33.sp,
                                        maxLines = 2
                                    )

                                    // Synopsis
                                    if (!m.plot.isNullOrBlank()) {
                                        Text(
                                            text = m.plot!!,
                                            color = AppColors.TextSecondary,
                                            fontSize = 13.5.sp,
                                            lineHeight = 20.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Resume Progress Indicator (when partially watched)
                                    if (m.watchProgress > 10000L && m.totalDuration > 0L) {
                                        val progress = (m.watchProgress.toFloat() / m.totalDuration.toFloat()).coerceIn(0f, 1f)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.fillMaxWidth(0.75f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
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
                                                text = formatPositionMs(m.watchProgress),
                                                color = AppColors.Brand,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // Unified Pill CTA Bar
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val playLabel = if (m.watchProgress > 10000L) {
                                            stringResource(R.string.detail_continue_at, formatPositionMs(m.watchProgress))
                                        } else {
                                            stringResource(R.string.action_play_now)
                                        }

                                        NeonPrimaryTvButton(
                                            text = playLabel,
                                            icon = Icons.Default.PlayArrow,
                                            focusRequester = playFocusRequester,
                                            onClick = { onPlay(m) }
                                        )

                                        NeonSecondaryTvButton(
                                            text = stringResource(if (m.isFavorite) R.string.fav_remove else R.string.fav_add),
                                            icon = if (m.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            onClick = { viewModel.toggleFavorite() }
                                        )

                                        NeonSecondaryTvButton(
                                            text = stringResource(R.string.generic_back),
                                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                                            onClick = onBack
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // ITEM 1: EDITORIAL CREDITS & PRODUCTION STRIP
                if (creditItems.isNotEmpty()) {
                    item(key = "movie_credits_${m.id}") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 36.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = AppColors.CanvasElevated,
                            border = BorderStroke(1.dp, AppColors.Outline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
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
                                            letterSpacing = 0.8.sp
                                        )
                                        Text(
                                            text = value,
                                            color = AppColors.TextPrimary,
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp,
                                            fontWeight = FontWeight.Medium,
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
                    item(key = "movie_related_${m.id}") {
                        MeemEditorialSectionHeader(
                            title = stringResource(R.string.detail_more_like_this),
                            horizontalPadding = 36.dp,
                            badge = "${relatedMovies.size}"
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 8.dp)
                            ) {
                                items(relatedMovies, key = { "rel_movie_${it.id}" }) { related ->
                                    TvRelatedMovieEditorialCard(
                                        movie = related,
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
}

@Composable
private fun TvRelatedMovieEditorialCard(
    movie: Movie,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = remember(movie.streamIcon, movie.backdropUrl) {
        movie.streamIcon?.takeIf { it.isNotBlank() } ?: movie.backdropUrl?.takeIf { it.isNotBlank() }
    }
    val cleanTitle = remember(movie.name) { resolveCardDisplayTitle(movie.name) }
    val qualityTag = remember(movie.name) { extractQualityTag(movie.name) }
    val languageTag = remember(movie.name) { extractLanguageTag(movie.name) }
    val yearTag = remember(movie.releaseDate) { movie.releaseDate?.take(4)?.takeIf { it.length == 4 } }

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(150),
        label = "relatedMovieScale"
    )

    Column(
        modifier = Modifier
            .width(140.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(14.dp, brandStyle.posterShape, ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                        .border(brandStyle.focusedBorderWidthDp, AppColors.Brand, brandStyle.posterShape)
                } else {
                    Modifier.border(brandStyle.borderWidthDp, AppColors.Outline, brandStyle.posterShape)
                }
            )
            .clip(brandStyle.posterShape)
            .background(AppColors.CanvasElevated)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(AppColors.Surface)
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cleanTitle,
                color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (movie.rating > 0) {
                    InlineMetaPill(
                        text = String.format(java.util.Locale.US, "★ %.1f", movie.rating),
                        inverted = isFocused
                    )
                }
                if (yearTag != null) {
                    InlineMetaPill(text = yearTag, inverted = isFocused)
                } else if (qualityTag != null) {
                    InlineMetaPill(text = qualityTag, inverted = isFocused)
                }
                if (languageTag != null) {
                    InlineMetaPill(text = languageTag, inverted = isFocused, accent = true)
                }
            }
        }
    }
}
