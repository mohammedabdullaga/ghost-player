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
import androidx.compose.material.icons.filled.AutoAwesome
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.GhostAppLogoPlaceholder
import com.eliteprime.app.ui.components.GhostEditorialSectionHeader
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.MobilePortraitSeriesDetailScreen
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.screens.details.SeriesDetailsViewModel
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.GhostTvPillChip
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.core.NeonSecondaryTvButton
import com.eliteprime.app.util.formatPositionMs
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val EPISODE_MARKER_REGEX = Regex("""S\d{1,2}E\d{1,3}""", RegexOption.IGNORE_CASE)

private fun cleanEpisodeTitle(rawTitle: String): String {
    val match = EPISODE_MARKER_REGEX.findAll(rawTitle).lastOrNull() ?: return rawTitle
    val rest = rawTitle.substring(match.range.last + 1).trim(' ', '-', '·', ':', '.')
    return rest.ifBlank { rawTitle }
}

@Composable
fun TvSeriesDetailsScreen(
    onBack: () -> Unit,
    onPlayEpisode: (Episode, String) -> Unit,
    onSeriesClick: (Series) -> Unit = {},
    viewModel: SeriesDetailsViewModel = hiltViewModel()
) {
    val series by viewModel.series.collectAsState()
    val seasons by viewModel.seasons.collectAsState()
    val selectedSeason by viewModel.selectedSeason.collectAsState()
    val resumeEpisode by viewModel.resumeEpisode.collectAsState()
    val episodeDownloads by viewModel.episodeDownloads.collectAsState()
    val relatedSeries by viewModel.relatedSeries.collectAsState()

    val playFocusRequester = remember { FocusRequester() }
    val scrollState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var heroHasFocus by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    val context = LocalContext.current
    val favAddedMsg = stringResource(R.string.fav_added)
    val favRemovedMsg = stringResource(R.string.fav_removed)

    LaunchedEffect(Unit) {
        viewModel.userMessage.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(series?.id) {
        if (series != null) {
            scrollState.scrollToItem(0, 0)
            delay(180)
            runCatching { playFocusRequester.requestFocus() }
        }
    }

    // Whenever D-pad focus returns from Seasons/Episodes/Related back to the top Hero stage,
    // scroll cleanly back to (0, 0) so the entire Hero card is visible with zero clipping.
    LaunchedEffect(heroHasFocus) {
        if (heroHasFocus) {
            withFrameNanos { }
            if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                scrollState.animateScrollToItem(0, 0)
            }
        }
    }

    val isTv = context.isTelevisionDevice()
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    if (!isTv && isPortrait && series != null) {
        MobilePortraitSeriesDetailScreen(
            series = series!!,
            seasons = seasons,
            selectedSeason = selectedSeason,
            resumeEpisode = resumeEpisode,
            episodeDownloads = episodeDownloads,
            relatedSeries = relatedSeries,
            onBack = onBack,
            onPlayEpisode = onPlayEpisode,
            onDownloadEpisode = { viewModel.downloadEpisode(it) },
            onSeriesClick = onSeriesClick,
            onToggleFavorite = { viewModel.toggleFavorite(favAddedMsg, favRemovedMsg) },
            onSelectSeason = { viewModel.selectSeason(it) }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
    ) {
        if (series == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Brand, strokeWidth = 2.5.dp)
            }
        } else {
            val s = series!!
            val cleanedSeriesName = remember(s.name) { resolveCardDisplayTitle(s.name) }
            val qualityTag = remember(s.name) { extractQualityTag(s.name) ?: "HD" }
            val languageTag = remember(s.name) { extractLanguageTag(s.name) }
            val yearTag = remember(s.releaseDate) { s.releaseDate?.take(4)?.takeIf { it.length == 4 } }
            val posterUrl = remember(s.cover, s.backdropUrl) {
                s.cover?.takeIf { it.isNotBlank() } ?: s.backdropUrl?.takeIf { it.isNotBlank() }
            }
            val backdropUrl = remember(s.backdropUrl, s.cover) {
                s.backdropUrl?.takeIf { it.isNotBlank() } ?: s.cover?.takeIf { it.isNotBlank() }
            }

            val creditItems = listOfNotNull(
                s.director?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_director) to it },
                s.cast?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.metadata_cast) to it }
            )
            val relatedSectionIndex = remember(creditItems.size, seasons.size) {
                1 + (if (seasons.isNotEmpty()) 1 else 0) + (if (creditItems.isNotEmpty()) 1 else 0)
            }

            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 24.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // ITEM 0: ASYMMETRIC SPLIT EDITORIAL SERIES SHOWCASE STAGE
                item(key = "series_hero_${s.id}") {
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
                                    .padding(horizontal = 26.dp, vertical = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(28.dp)
                            ) {
                                // Start: Angled layered 2:3 framed poster showcase
                                Box(
                                    modifier = Modifier
                                        .width(172.dp)
                                        .height(238.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(152.dp, 224.dp)
                                            .offset(x = (-7).dp, y = 5.dp)
                                            .rotate(-4.2f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(AppColors.SurfaceEmphasis)
                                            .border(
                                                1.dp,
                                                AppColors.Brand.copy(alpha = 0.32f),
                                                RoundedCornerShape(18.dp)
                                            )
                                    )

                                    Surface(
                                        modifier = Modifier
                                            .size(152.dp, 224.dp)
                                            .offset(x = 5.dp),
                                        shape = RoundedCornerShape(18.dp),
                                        color = AppColors.Surface,
                                        border = BorderStroke(1.5.dp, AppColors.Outline),
                                        shadowElevation = 14.dp
                                    ) {
                                        if (posterUrl != null) {
                                            SubcomposeAsyncImage(
                                                model = posterUrl,
                                                contentDescription = cleanedSeriesName,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop,
                                                loading = { ShimmerBox(Modifier.fillMaxSize()) },
                                                error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                                            )
                                        } else {
                                            GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
                                        }
                                    }
                                }

                                // End: Structured editorial metadata rail & pill actions
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(11.dp)
                                ) {
                                    // Top metadata pills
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
                                                text = (s.genre?.takeIf { it.isNotBlank() } ?: stringResource(R.string.nav_series)).uppercase(),
                                                color = AppColors.Brand,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.8.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }

                                        if (s.rating > 0) {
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
                                                        text = String.format(java.util.Locale.US, "%.1f", s.rating),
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

                                        val seasonsLabel = if (seasons.isNotEmpty()) {
                                            if (seasons.size == 1) stringResource(R.string.detail_season_single)
                                            else stringResource(R.string.detail_seasons_count, seasons.size)
                                        } else null
                                        val trailingMeta = listOfNotNull(yearTag, seasonsLabel).joinToString(" • ")
                                        if (trailingMeta.isNotBlank()) {
                                            Text(
                                                text = trailingMeta,
                                                color = AppColors.TextSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    // Crisp Editorial Title
                                    Text(
                                        text = cleanedSeriesName,
                                        color = AppColors.TextPrimary,
                                        fontSize = 27.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        lineHeight = 32.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    // Synopsis
                                    if (!s.plot.isNullOrBlank()) {
                                        Text(
                                            text = s.plot!!,
                                            color = AppColors.TextSecondary,
                                            fontSize = 13.5.sp,
                                            lineHeight = 19.5.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))

                                    // Unified Pill CTA Bar
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        val playText = when {
                                            resumeEpisode != null -> stringResource(
                                                R.string.detail_continue_episode,
                                                resumeEpisode!!.episodeNumber
                                            )
                                            else -> stringResource(R.string.detail_play_episode_1)
                                        }

                                        NeonPrimaryTvButton(
                                            text = playText,
                                            icon = Icons.Default.PlayArrow,
                                            focusRequester = playFocusRequester,
                                            onClick = {
                                                val target = resumeEpisode
                                                    ?: selectedSeason?.episodes?.firstOrNull()
                                                    ?: seasons.firstOrNull()?.episodes?.firstOrNull()
                                                target?.let { onPlayEpisode(it, s.name) }
                                            }
                                        )

                                        NeonSecondaryTvButton(
                                            text = stringResource(if (s.isFavorite) R.string.fav_remove else R.string.fav_add),
                                            icon = if (s.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                            onClick = { viewModel.toggleFavorite(favAddedMsg, favRemovedMsg) }
                                        )

                                        if (relatedSeries.isNotEmpty()) {
                                            NeonSecondaryTvButton(
                                                text = stringResource(R.string.detail_more_like_this),
                                                icon = Icons.Default.AutoAwesome,
                                                onClick = {
                                                    scope.launch {
                                                        scrollState.animateScrollToItem(relatedSectionIndex)
                                                    }
                                                }
                                            )
                                        }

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

                // ITEM 1: SEASONS PILL SELECTOR + EPISODES SHELF (Immediately accessible below Hero)
                if (seasons.isNotEmpty()) {
                    item(key = "series_seasons_episodes_${s.id}") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GhostEditorialSectionHeader(
                                title = stringResource(R.string.detail_seasons_episodes),
                                horizontalPadding = 36.dp,
                                badge = selectedSeason?.let {
                                    stringResource(R.string.detail_episodes_count, it.episodes.size)
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    // Season Pills Row
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 36.dp, vertical = 4.dp)
                                    ) {
                                        items(seasons, key = { "season_${it.season.id}" }) { swE ->
                                            val isSelected = selectedSeason?.season?.id == swE.season.id
                                            GhostTvPillChip(
                                                label = swE.season.name,
                                                badge = "${swE.episodes.size}",
                                                selected = isSelected,
                                                onClick = { viewModel.selectSeason(swE) }
                                            )
                                        }
                                    }

                                    // Episodes Horizontal Shelf
                                    val episodes = selectedSeason?.episodes.orEmpty()
                                    if (episodes.isNotEmpty()) {
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 6.dp)
                                        ) {
                                            items(episodes, key = { "tv_ep_${it.id}" }) { episode ->
                                                TvEpisodeEditorialCard(
                                                    episode = episode,
                                                    fallbackImageUrl = posterUrl,
                                                    isResumeEpisode = resumeEpisode?.id == episode.id,
                                                    onClick = { onPlayEpisode(episode, s.name) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ITEM 2: OPTIONAL EDITORIAL CREDITS STRIP (Below Episodes so playback comes first)
                if (creditItems.isNotEmpty()) {
                    item(key = "series_credits_${s.id}") {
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
                                    .padding(horizontal = 24.dp, vertical = 14.dp),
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

                // ITEM 3: MORE LIKE THIS SHELF
                if (relatedSeries.isNotEmpty()) {
                    item(key = "series_related_${s.id}") {
                        GhostEditorialSectionHeader(
                            title = stringResource(R.string.detail_more_like_this),
                            horizontalPadding = 36.dp,
                            badge = "${relatedSeries.size}"
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = PaddingValues(horizontal = 36.dp, vertical = 8.dp)
                            ) {
                                items(relatedSeries, key = { "rel_series_${it.id}" }) { related ->
                                    TvRelatedSeriesEditorialCard(
                                        series = related,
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
}

@Composable
private fun TvEpisodeEditorialCard(
    episode: Episode,
    fallbackImageUrl: String? = null,
    isResumeEpisode: Boolean = false,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val displayTitle = remember(episode.title, episode.episodeNumber) {
        cleanEpisodeTitle(episode.title).ifBlank { "Episode ${episode.episodeNumber}" }
    }
    val artworkUrl = remember(episode.coverUrl, fallbackImageUrl) {
        episode.coverUrl?.takeIf { it.isNotBlank() } ?: fallbackImageUrl?.takeIf { it.isNotBlank() }
    }
    val progressFraction = remember(episode.watchProgress, episode.totalDuration) {
        if (episode.watchProgress > 0 && episode.totalDuration > 0) {
            (episode.watchProgress.toFloat() / episode.totalDuration.toFloat()).coerceIn(0f, 1f)
        } else 0f
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(200),
        label = "tvEpisodeScale"
    )

    Column(
        modifier = Modifier
            .width(268.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(14.dp, RoundedCornerShape(18.dp), ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                        .border(2.dp, AppColors.Brand, RoundedCornerShape(18.dp))
                } else {
                    Modifier.border(
                        1.dp,
                        if (isResumeEpisode) AppColors.Brand.copy(alpha = 0.55f) else AppColors.Outline,
                        RoundedCornerShape(18.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(18.dp))
            .background(AppColors.CanvasElevated)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        // 16:9 Thumbnail
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(AppColors.Surface)
        ) {
            if (artworkUrl != null) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(artworkUrl)
                        .size(Size(640, 360))
                        .precision(Precision.INEXACT)
                        .build(),
                    contentDescription = displayTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                    error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.45f) }
                )
            } else {
                GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.45f)
            }

            if (isResumeEpisode) {
                Surface(
                    color = AppColors.Brand,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .padding(10.dp)
                        .align(Alignment.TopEnd)
                ) {
                    Text(
                        text = stringResource(R.string.generic_status_watching),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        color = AppColors.Canvas,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.BottomStart)
                        .background(AppColors.Canvas.copy(alpha = 0.65f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .fillMaxHeight()
                            .background(AppColors.Brand)
                    )
                }
            }
        }

        // Fixed-height editorial footer so episode label, title, and duration never clip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InlineMetaPill(
                    text = "EP ${episode.episodeNumber}",
                    inverted = isFocused,
                    accent = !isFocused
                )

                val metaRight = when {
                    episode.watchProgress > 10000L -> formatPositionMs(episode.watchProgress)
                    !episode.duration.isNullOrBlank() -> episode.duration!!
                    else -> null
                }
                if (metaRight != null) {
                    Text(
                        text = metaRight,
                        color = if (isFocused) AppColors.Canvas.copy(alpha = 0.85f) else AppColors.TextTertiary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Text(
                text = displayTitle,
                color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TvRelatedSeriesEditorialCard(
    series: Series,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = remember(series.cover, series.backdropUrl) {
        series.cover?.takeIf { it.isNotBlank() } ?: series.backdropUrl?.takeIf { it.isNotBlank() }
    }
    val cleanTitle = remember(series.name) { resolveCardDisplayTitle(series.name) }
    val qualityTag = remember(series.name) { extractQualityTag(series.name) }
    val languageTag = remember(series.name) { extractLanguageTag(series.name) }
    val yearTag = remember(series.releaseDate) { series.releaseDate?.take(4)?.takeIf { it.length == 4 } }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(200),
        label = "relatedSeriesScale"
    )

    Column(
        modifier = Modifier
            .width(140.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                        .border(2.dp, AppColors.Brand, RoundedCornerShape(16.dp))
                } else {
                    Modifier.border(1.dp, AppColors.Outline, RoundedCornerShape(16.dp))
                }
            )
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.CanvasElevated)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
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
                    error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                )
            } else {
                GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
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
                if (series.rating > 0) {
                    InlineMetaPill(
                        text = String.format(java.util.Locale.US, "★ %.1f", series.rating),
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
