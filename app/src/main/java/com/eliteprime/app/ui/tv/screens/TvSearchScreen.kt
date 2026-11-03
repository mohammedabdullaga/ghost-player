package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.ArenaLiveThumbnailPlaceholder
import com.eliteprime.app.ui.screens.search.SearchResultFilter
import com.eliteprime.app.ui.screens.search.SearchViewModel
import com.eliteprime.app.ui.tv.core.*
import com.eliteprime.app.util.DeviceRenderProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object SearchTvTheme {
    val Background = Color(0xFF0B0E14)
    val PanelTop = Color(0xFF131926)
    val PanelBottom = Color(0xFF0E131D)
    val CardTitleBg = Color(0xFF151B26)
    val PrimaryTeal = Color(0xFF00D2C4)
    val AccentCyan = Color(0xFF00E5FF)
    val TextWhite = Color(0xFFF2F5FA)
    val TextMuted = Color(0xFF8A94A6)
    val StarGold = Color(0xFFFFC107)
}

@Composable
fun TvSearchScreen(
    onBack: () -> Unit,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onChannelClick: (LiveStream) -> Unit,
    onNavigateToHome: () -> Unit = onBack,
    onNavigateToLive: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()
    val selectedFilter = uiState.activeFilter
    val searchFocusRequester = remember { FocusRequester() }
    val topBarFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val itemFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    var lastFocusedId by rememberSaveable { mutableStateOf<Long?>(null) }
    val scope = rememberCoroutineScope()

    val totalResultsCount = uiState.movies.size + uiState.series.size + uiState.channels.size

    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        if (lastFocusedId == null) {
            delay(250)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val capturedId = lastFocusedId
        if (capturedId != null) {
            scope.launch {
                val isMovie = uiState.movies.any { it.id == capturedId }
                val isSeries = uiState.series.any { it.id == capturedId }
                val isChannel = uiState.channels.any { it.id == capturedId }

                val sectionIndex = when {
                    isMovie -> 0
                    isSeries -> if (uiState.movies.isNotEmpty() && (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.MOVIES)) 1 else 0
                    isChannel -> {
                        var idx = 0
                        if (uiState.movies.isNotEmpty() && (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.MOVIES)) idx++
                        if (uiState.series.isNotEmpty() && (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.SERIES)) idx++
                        idx
                    }
                    else -> 0
                }

                try { listState.scrollToItem(sectionIndex) } catch (_: Exception) {}
                delay(120)

                repeat(15) {
                    try {
                        val requester = itemFocusRequesters[capturedId]
                        if (requester != null) {
                            requester.requestFocus()
                            return@launch
                        }
                    } catch (_: Exception) {}
                    delay(60)
                }
            }
        }
    }

    val panelBrush = remember {
        Brush.verticalGradient(listOf(SearchTvTheme.PanelTop, SearchTvTheme.PanelBottom))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SearchTvTheme.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Unified Modern Top Navigation Bar
            ArenaTopBar(
                activeTab = TvNavTab.SEARCH,
                isScrolled = true,
                topBarFocusRequester = topBarFocusRequester,
                onTabSelected = { tab ->
                    when (tab) {
                        TvNavTab.HOME -> onNavigateToHome()
                        TvNavTab.LIVE -> onNavigateToLive()
                        TvNavTab.MOVIES -> onNavigateToMovies()
                        TvNavTab.SERIES -> onNavigateToSeries()
                        TvNavTab.FAVORITES -> onNavigateToFavorites()
                        TvNavTab.SEARCH -> {}
                    }
                },
                onNavigateToSettings = onNavigateToSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 8.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 36.dp, end = 36.dp, top = 4.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 2. Glassmorphic Search & Filter Control Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(panelBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x1F00E5FF))
                                .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = SearchTvTheme.AccentCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        var isSearchFieldFocused by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { viewModel.onQueryChange(it) },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { isSearchFieldFocused = it.isFocused },
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            ),
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.search_placeholder),
                                    color = SearchTvTheme.TextMuted,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = if (isSearchFieldFocused) SearchTvTheme.AccentCyan else SearchTvTheme.TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(end = 8.dp)
                                ) {
                                    if (query.isNotEmpty()) {
                                        Box(
                                            modifier = Modifier
                                                .background(Color(0x1F00E5FF), RoundedCornerShape(8.dp))
                                                .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                text = "$totalResultsCount نتيجة",
                                                color = SearchTvTheme.AccentCyan,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                        IconButton(
                                            onClick = { viewModel.onQueryChange("") },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = SearchTvTheme.PrimaryTeal,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.12f),
                                focusedContainerColor = Color(0xFF0B0E14),
                                unfocusedContainerColor = Color(0xFF0E131D),
                                cursorColor = SearchTvTheme.AccentCyan
                            ),
                            keyboardOptions = KeyboardOptions(
                                hintLocales = LocaleList(Locale("ar"), Locale("en"))
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }

                    // Filter Chips Row
                    if (query.isNotEmpty()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TvSearchFilterChip(
                                label = stringResource(R.string.filter_all),
                                count = totalResultsCount,
                                icon = Icons.Default.GridView,
                                isSelected = selectedFilter == SearchResultFilter.ALL,
                                onClick = { viewModel.setFilter(SearchResultFilter.ALL) }
                            )
                            TvSearchFilterChip(
                                label = stringResource(R.string.filter_movies),
                                count = uiState.movies.size,
                                icon = Icons.Default.Movie,
                                isSelected = selectedFilter == SearchResultFilter.MOVIES,
                                onClick = { viewModel.setFilter(SearchResultFilter.MOVIES) }
                            )
                            TvSearchFilterChip(
                                label = stringResource(R.string.filter_series),
                                count = uiState.series.size,
                                icon = Icons.Default.VideoLibrary,
                                isSelected = selectedFilter == SearchResultFilter.SERIES,
                                onClick = { viewModel.setFilter(SearchResultFilter.SERIES) }
                            )
                            TvSearchFilterChip(
                                label = stringResource(R.string.generic_live) + " " + stringResource(R.string.generic_channels),
                                count = uiState.channels.size,
                                icon = Icons.Default.LiveTv,
                                isSelected = selectedFilter == SearchResultFilter.LIVE_TV,
                                onClick = { viewModel.setFilter(SearchResultFilter.LIVE_TV) }
                            )
                        }
                    }
                }

                // 3. Glassmorphic Results Panel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(panelBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                ) {
                    if (query.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x1400E5FF))
                                        .border(1.dp, Color(0x3300E5FF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = SearchTvTheme.AccentCyan,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.search_idle_title),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp
                                )
                                Text(
                                    text = stringResource(R.string.search_idle_desc),
                                    color = SearchTvTheme.TextMuted,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else if (uiState.isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = SearchTvTheme.AccentCyan,
                                modifier = Modifier.size(36.dp),
                                strokeWidth = 3.dp
                            )
                        }
                    } else if (uiState.movies.isEmpty() && uiState.series.isEmpty() && uiState.channels.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SearchOff,
                                    contentDescription = null,
                                    tint = SearchTvTheme.TextMuted,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = stringResource(R.string.search_no_results),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(26.dp)
                        ) {
                            // 1. MOVIES SECTION
                            if ((selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.MOVIES) && uiState.movies.isNotEmpty()) {
                                item {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SearchSectionLabelV3(
                                            title = stringResource(R.string.nav_movies),
                                            count = uiState.movies.size,
                                            icon = Icons.Default.Movie
                                        )
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            contentPadding = PaddingValues(horizontal = 20.dp)
                                        ) {
                                            items(uiState.movies, key = { "search_mv_${it.id}" }) { movie ->
                                                val requester = itemFocusRequesters.getOrPut(movie.id) { FocusRequester() }
                                                TvSearchPosterCardV3(
                                                    title = cleanStreamName(movie.name),
                                                    posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                                    rating = movie.rating,
                                                    modifier = Modifier
                                                        .focusRequester(requester)
                                                        .onFocusChanged { if (it.isFocused) lastFocusedId = movie.id },
                                                    onClick = { onMovieClick(movie) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. SERIES SECTION
                            if ((selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.SERIES) && uiState.series.isNotEmpty()) {
                                item {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SearchSectionLabelV3(
                                            title = stringResource(R.string.nav_series),
                                            count = uiState.series.size,
                                            icon = Icons.Default.VideoLibrary
                                        )
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            contentPadding = PaddingValues(horizontal = 20.dp)
                                        ) {
                                            items(uiState.series, key = { "search_sr_${it.id}" }) { series ->
                                                val requester = itemFocusRequesters.getOrPut(series.id) { FocusRequester() }
                                                TvSearchPosterCardV3(
                                                    title = cleanStreamName(series.name),
                                                    posterUrl = series.cover ?: series.backdropUrl,
                                                    rating = series.rating,
                                                    modifier = Modifier
                                                        .focusRequester(requester)
                                                        .onFocusChanged { if (it.isFocused) lastFocusedId = series.id },
                                                    onClick = { onSeriesClick(series) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. LIVE TV SECTION
                            if ((selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.LIVE_TV) && uiState.channels.isNotEmpty()) {
                                item {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        SearchSectionLabelV3(
                                            title = stringResource(R.string.generic_live) + " " + stringResource(R.string.generic_channels),
                                            count = uiState.channels.size,
                                            icon = Icons.Default.LiveTv
                                        )
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            contentPadding = PaddingValues(horizontal = 20.dp)
                                        ) {
                                            items(uiState.channels, key = { "search_ch_${it.id}" }) { channel ->
                                                val requester = itemFocusRequesters.getOrPut(channel.id) { FocusRequester() }
                                                TvSearchChannelCardV3(
                                                    channel = channel,
                                                    modifier = Modifier
                                                        .focusRequester(requester)
                                                        .onFocusChanged { if (it.isFocused) lastFocusedId = channel.id },
                                                    onClick = { onChannelClick(channel) }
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
}

@Composable
private fun TvSearchFilterChip(
    label: String,
    count: Int,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isLite = DeviceRenderProfile.isLiteMode()

    val containerBg = when {
        isFocused -> SearchTvTheme.PrimaryTeal
        isSelected -> Color(0x2900E5FF)
        else -> Color(0x0DFFFFFF)
    }

    val contentColor = when {
        isFocused -> Color(0xFF080A0F)
        isSelected -> Color.White
        else -> Color(0xFFCBD5E1)
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .height(40.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isLite) 1.0f else 1.03f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerBg,
            focusedContainerColor = SearchTvTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isSelected) {
                Border(BorderStroke(1.5.dp, Color(0x8000E5FF)))
            } else {
                Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)))
            },
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    isFocused -> Color(0xFF080A0F)
                    isSelected -> SearchTvTheme.AccentCyan
                    else -> SearchTvTheme.TextMuted
                },
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = 12.5.sp,
                fontWeight = if (isFocused || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
            )
            Box(
                modifier = Modifier
                    .background(
                        color = when {
                            isFocused -> Color(0x26080A0F)
                            isSelected -> Color(0x3300E5FF)
                            else -> Color(0x14FFFFFF)
                        },
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text(
                    text = count.toString(),
                    color = when {
                        isFocused -> Color(0xFF080A0F)
                        isSelected -> SearchTvTheme.AccentCyan
                        else -> SearchTvTheme.TextMuted
                    },
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun SearchSectionLabelV3(
    title: String,
    count: Int,
    icon: ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(SearchTvTheme.AccentCyan)
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SearchTvTheme.AccentCyan,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp
            )
        }
        Box(
            modifier = Modifier
                .background(Color(0x1F00E5FF), RoundedCornerShape(8.dp))
                .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Text(
                text = "$count " + stringResource(R.string.generic_results),
                color = SearchTvTheme.AccentCyan,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun TvSearchPosterCardV3(
    title: String,
    posterUrl: String?,
    rating: Double = 0.0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val imageRequest = remember(posterUrl) {
        ImageRequest.Builder(context)
            .data(posterUrl)
            .size(Size(300, 450))
            .precision(Precision.INEXACT)
            .build()
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .width(152.dp)
            .height(232.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SearchTvTheme.CardTitleBg,
            focusedContainerColor = SearchTvTheme.CardTitleBg
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))),
            focusedBorder = Border(BorderStroke(2.5.dp, SearchTvTheme.PrimaryTeal))
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) },
                    error = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) }
                )

                if (rating > 0.0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .background(Color(0xD90B0E14), RoundedCornerShape(6.dp))
                            .border(0.5.dp, Color(0x66FFC107), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = java.lang.String.format(java.util.Locale.US, "★ %.1f", rating),
                            color = SearchTvTheme.StarGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Always-visible high-contrast bottom title bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .background(if (isFocused) SearchTvTheme.PrimaryTeal else SearchTvTheme.CardTitleBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = title,
                    color = if (isFocused) Color(0xFF080A0F) else SearchTvTheme.TextWhite,
                    fontSize = 12.5.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
                )
            }
        }
    }
}

@Composable
private fun TvSearchChannelCardV3(
    channel: LiveStream,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val imageRequest = remember(channel.streamIcon) {
        ImageRequest.Builder(context)
            .data(channel.streamIcon)
            .size(Size(180, 180))
            .precision(Precision.INEXACT)
            .build()
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .width(156.dp)
            .height(162.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = SearchTvTheme.CardTitleBg,
            focusedContainerColor = SearchTvTheme.CardTitleBg
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))),
            focusedBorder = Border(BorderStroke(2.5.dp, SearchTvTheme.PrimaryTeal))
        )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF101622)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .background(Color(0x2900E5FF), RoundedCornerShape(6.dp))
                        .border(0.5.dp, Color(0x8000E5FF), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "LIVE",
                        color = SearchTvTheme.AccentCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                if (channel.isFavorite) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = SearchTvTheme.StarGold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(15.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color(0xFF182030))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(13.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SubcomposeAsyncImage(
                        model = imageRequest,
                        contentDescription = channel.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        loading = {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(0.7f),
                                contentScale = ContentScale.Fit
                            )
                        },
                        error = {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(0.7f),
                                contentScale = ContentScale.Fit
                            )
                        }
                    )
                }
            }

            // Always-visible high-contrast bottom title bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(if (isFocused) SearchTvTheme.PrimaryTeal else SearchTvTheme.CardTitleBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = channel.name,
                    color = if (isFocused) Color(0xFF080A0F) else SearchTvTheme.TextWhite,
                    fontSize = 12.5.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
                )
            }
        }
    }
}
