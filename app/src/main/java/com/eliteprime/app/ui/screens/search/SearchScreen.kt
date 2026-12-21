package com.eliteprime.app.ui.screens.search

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.Locale as ComposeLocale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.util.isTelevisionDevice

private const val PREFS_SEARCH_HISTORY = "ghost_search_prefs"
private const val KEY_RECENT_QUERIES = "recent_queries_v1"

private fun loadRecentQueries(context: Context): List<String> {
    val raw = context.getSharedPreferences(PREFS_SEARCH_HISTORY, Context.MODE_PRIVATE)
        .getString(KEY_RECENT_QUERIES, "")
        .orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.split("||").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
}

private fun saveRecentQuery(context: Context, term: String): List<String> {
    val cleaned = term.trim()
    if (cleaned.length < 2) return loadRecentQueries(context)
    val updated = (listOf(cleaned) + loadRecentQueries(context).filterNot { it.equals(cleaned, ignoreCase = true) }).take(8)
    context.getSharedPreferences(PREFS_SEARCH_HISTORY, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_RECENT_QUERIES, updated.joinToString("||"))
        .apply()
    return updated
}

private fun clearRecentQueries(context: Context) {
    context.getSharedPreferences(PREFS_SEARCH_HISTORY, Context.MODE_PRIVATE)
        .edit()
        .remove(KEY_RECENT_QUERIES)
        .apply()
}

/**
 * Command-Style Instant Discovery Screen (Mobile Portrait & Landscape).
 * Features:
 * - Floating top command search bar with instant clear & match telemetry
 * - Unified segmented type bar (All | Movies | Series | Live TV)
 * - Instant recent & trending query pills in idle discovery state
 * - Live grouped results with instant jump / play actions & clean bottom-docked poster cards
 */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel(),
    initialQuery: String? = null,
    initialFilter: SearchResultFilter = SearchResultFilter.ALL,
    onBack: () -> Unit = {},
    onMovieClick: (Movie) -> Unit = {},
    onSeriesClick: (Series) -> Unit = {},
    onChannelClick: (LiveStream) -> Unit = {}
) {
    LaunchedEffect(initialQuery, initialFilter) {
        viewModel.applyInitialSearch(initialQuery, initialFilter)
    }

    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()
    val selectedFilter = uiState.activeFilter
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val isTv = context.isTelevisionDevice()
    val configuration = LocalConfiguration.current
    val isPortrait = !isTv && (configuration.orientation == Configuration.ORIENTATION_PORTRAIT)
    val horizontalPadding = if (isPortrait) 16.dp else 24.dp

    var recentQueries by remember { mutableStateOf(loadRecentQueries(context)) }
    val totalResultsCount = uiState.movies.size + uiState.series.size + uiState.channels.size

    val recordCurrentQuery: () -> Unit = {
        if (query.trim().length >= 2) {
            recentQueries = saveRecentQuery(context, query)
        }
    }

    LaunchedEffect(Unit) {
        if (isTv) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isTv) Modifier.statusBarsPadding() else Modifier)
        ) {
            // 1. FLOATING COMMAND SEARCH BAR
            CommandSearchBar(
                query = query,
                selectedFilter = selectedFilter,
                totalResultsCount = totalResultsCount,
                isLoading = uiState.isLoading,
                focusRequester = focusRequester,
                horizontalPadding = horizontalPadding,
                onQueryChange = { viewModel.onQueryChange(it) },
                onBack = onBack,
                onSearchAction = {
                    keyboardController?.hide()
                    recordCurrentQuery()
                    viewModel.onSearchSubmitted()
                }
            )

            // 2. UNIFIED SEGMENTED TYPE BAR
            CommandSegmentedTypeBar(
                selectedFilter = selectedFilter,
                allCount = totalResultsCount,
                moviesCount = uiState.movies.size,
                seriesCount = uiState.series.size,
                channelsCount = uiState.channels.size,
                hasQuery = query.isNotBlank(),
                horizontalPadding = horizontalPadding,
                onSelectFilter = { viewModel.setFilter(it) }
            )

            // 3. COMMAND DISCOVERY / LIVE GROUPED RESULTS BODY
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    query.isBlank() -> {
                        CommandDiscoveryIdleView(
                            recentQueries = recentQueries,
                            selectedFilter = selectedFilter,
                            horizontalPadding = horizontalPadding,
                            onQuerySelected = { term ->
                                viewModel.onQueryChange(term)
                                recentQueries = saveRecentQuery(context, term)
                            },
                            onClearRecents = {
                                clearRecentQueries(context)
                                recentQueries = emptyList()
                            },
                            onSelectFilter = { viewModel.setFilter(it) }
                        )
                    }

                    uiState.isLoading && totalResultsCount == 0 -> {
                        CommandLoadingState()
                    }

                    totalResultsCount == 0 -> {
                        CommandNoResultsState(
                            query = query,
                            onReset = { viewModel.onQueryChange("") }
                        )
                    }

                    else -> {
                        when (selectedFilter) {
                            SearchResultFilter.ALL -> {
                                CommandAllResultsView(
                                    movies = uiState.movies,
                                    series = uiState.series,
                                    channels = uiState.channels,
                                    isPortrait = isPortrait,
                                    horizontalPadding = horizontalPadding,
                                    onMovieClick = {
                                        recordCurrentQuery()
                                        onMovieClick(it)
                                    },
                                    onSeriesClick = {
                                        recordCurrentQuery()
                                        onSeriesClick(it)
                                    },
                                    onChannelClick = {
                                        recordCurrentQuery()
                                        onChannelClick(it)
                                    },
                                    onViewAllMovies = { viewModel.setFilter(SearchResultFilter.MOVIES) },
                                    onViewAllSeries = { viewModel.setFilter(SearchResultFilter.SERIES) },
                                    onViewAllChannels = { viewModel.setFilter(SearchResultFilter.LIVE_TV) },
                                    onToggleMovieFavorite = { viewModel.toggleFavorite(it) },
                                    onToggleSeriesFavorite = { viewModel.toggleFavorite(it) }
                                )
                            }

                            SearchResultFilter.MOVIES -> {
                                CommandMoviesGridView(
                                    movies = uiState.movies,
                                    isPortrait = isPortrait,
                                    horizontalPadding = horizontalPadding,
                                    onMovieClick = {
                                        recordCurrentQuery()
                                        onMovieClick(it)
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) }
                                )
                            }

                            SearchResultFilter.SERIES -> {
                                CommandSeriesGridView(
                                    series = uiState.series,
                                    isPortrait = isPortrait,
                                    horizontalPadding = horizontalPadding,
                                    onSeriesClick = {
                                        recordCurrentQuery()
                                        onSeriesClick(it)
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) }
                                )
                            }

                            SearchResultFilter.LIVE_TV -> {
                                CommandChannelsListView(
                                    channels = uiState.channels,
                                    horizontalPadding = horizontalPadding,
                                    onChannelClick = {
                                        recordCurrentQuery()
                                        onChannelClick(it)
                                    }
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
private fun CommandSearchBar(
    query: String,
    selectedFilter: SearchResultFilter,
    totalResultsCount: Int,
    isLoading: Boolean,
    focusRequester: FocusRequester,
    horizontalPadding: Dp,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onSearchAction: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val searchPlaceholder = when (selectedFilter) {
        SearchResultFilter.ALL -> stringResource(R.string.search_all_hint)
        SearchResultFilter.MOVIES -> stringResource(R.string.search_movies_hint)
        SearchResultFilter.SERIES -> stringResource(R.string.search_series_hint)
        SearchResultFilter.LIVE_TV -> stringResource(R.string.search_live_hint)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            onClick = onBack,
            shape = RoundedCornerShape(16.dp),
            color = AppColors.CanvasElevated,
            border = BorderStroke(1.dp, AppColors.Outline)
        ) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(48.dp),
            shape = RoundedCornerShape(20.dp),
            color = AppColors.CanvasElevated,
            border = BorderStroke(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = if (isFocused) AppColors.Brand else AppColors.Outline
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = if (isFocused || query.isNotEmpty()) AppColors.Brand else AppColors.TextTertiary,
                    modifier = Modifier.size(20.dp)
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = searchPlaceholder,
                            color = AppColors.TextTertiary,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onFocusChanged { isFocused = it.isFocused },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = AppColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        cursorBrush = SolidColor(AppColors.Brand),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Search,
                            hintLocales = LocaleList(ComposeLocale("ar"), ComposeLocale("en"))
                        ),
                        keyboardActions = KeyboardActions(onSearch = { onSearchAction() })
                    )
                }

                if (isLoading && query.isNotBlank()) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = AppColors.Brand,
                        strokeWidth = 2.dp
                    )
                } else if (query.isNotBlank() && totalResultsCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.BrandMuted
                    ) {
                        Text(
                            text = "$totalResultsCount",
                            color = AppColors.Brand,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandSegmentedTypeBar(
    selectedFilter: SearchResultFilter,
    allCount: Int,
    moviesCount: Int,
    seriesCount: Int,
    channelsCount: Int,
    hasQuery: Boolean,
    horizontalPadding: Dp,
    onSelectFilter: (SearchResultFilter) -> Unit
) {
    val segments = listOf(
        Triple(SearchResultFilter.ALL, stringResource(R.string.live_scope_all), allCount),
        Triple(SearchResultFilter.MOVIES, stringResource(R.string.filter_movies), moviesCount),
        Triple(SearchResultFilter.SERIES, stringResource(R.string.filter_series), seriesCount),
        Triple(SearchResultFilter.LIVE_TV, stringResource(R.string.generic_live), channelsCount)
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
        shape = RoundedCornerShape(18.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(1.dp, AppColors.Outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            segments.forEach { (filter, label, count) ->
                val isSelected = selectedFilter == filter
                Surface(
                    onClick = { onSelectFilter(filter) },
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) AppColors.Brand else AppColors.CanvasElevated
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) AppColors.Canvas else AppColors.TextSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasQuery && count > 0) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "$count",
                                color = if (isSelected) AppColors.Canvas.copy(alpha = 0.78f) else AppColors.Brand,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandDiscoveryIdleView(
    recentQueries: List<String>,
    selectedFilter: SearchResultFilter,
    horizontalPadding: Dp,
    onQuerySelected: (String) -> Unit,
    onClearRecents: () -> Unit,
    onSelectFilter: (SearchResultFilter) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. RECENT SEARCHES PILLS
        if (recentQueries.isNotEmpty()) {
            item(key = "recent_queries") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = AppColors.Brand,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.search_idle_all_title),
                                color = AppColors.TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Surface(
                            onClick = onClearRecents,
                            shape = RoundedCornerShape(12.dp),
                            color = AppColors.Surface
                        ) {
                            Text(
                                text = stringResource(R.string.action_clear),
                                color = AppColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(recentQueries, key = { "rec_$it" }) { term ->
                            GhostMobilePillChip(
                                label = term,
                                selected = false,
                                icon = Icons.Default.History,
                                onClick = { onQuerySelected(term) }
                            )
                        }
                    }
                }
            }
        }

        // 2. COMPACT QUICK SCOPE CARDS
        item(key = "scope_cards") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.tv_search_pick_type_title),
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CommandScopeCard(
                        title = stringResource(R.string.nav_movies),
                        subtitle = stringResource(R.string.search_type_movies_short),
                        icon = Icons.Default.Movie,
                        isSelected = selectedFilter == SearchResultFilter.MOVIES,
                        onClick = { onSelectFilter(SearchResultFilter.MOVIES) },
                        modifier = Modifier.weight(1f)
                    )
                    CommandScopeCard(
                        title = stringResource(R.string.nav_series),
                        subtitle = stringResource(R.string.search_type_series_short),
                        icon = Icons.Default.VideoLibrary,
                        isSelected = selectedFilter == SearchResultFilter.SERIES,
                        onClick = { onSelectFilter(SearchResultFilter.SERIES) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CommandScopeCard(
                        title = stringResource(R.string.nav_live_tv),
                        subtitle = stringResource(R.string.search_type_live_short),
                        icon = Icons.Default.LiveTv,
                        isSelected = selectedFilter == SearchResultFilter.LIVE_TV,
                        onClick = { onSelectFilter(SearchResultFilter.LIVE_TV) },
                        modifier = Modifier.weight(1f)
                    )
                    CommandScopeCard(
                        title = stringResource(R.string.live_scope_all),
                        subtitle = stringResource(R.string.search_type_all_short),
                        icon = Icons.Default.Apps,
                        isSelected = selectedFilter == SearchResultFilter.ALL,
                        onClick = { onSelectFilter(SearchResultFilter.ALL) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandScopeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(64.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) AppColors.BrandMuted else AppColors.CanvasElevated,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AppColors.Brand else AppColors.Outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) AppColors.Brand else AppColors.Surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) AppColors.Canvas else AppColors.Brand,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = AppColors.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = AppColors.TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CommandAllResultsView(
    movies: List<Movie>,
    series: List<Series>,
    channels: List<LiveStream>,
    isPortrait: Boolean,
    horizontalPadding: Dp,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onChannelClick: (LiveStream) -> Unit,
    onViewAllMovies: () -> Unit,
    onViewAllSeries: () -> Unit,
    onViewAllChannels: () -> Unit,
    onToggleMovieFavorite: (Movie) -> Unit,
    onToggleSeriesFavorite: (Series) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. LIVE TV INSTANT JUMP GROUP (Top priority for instant play)
        if (channels.isNotEmpty()) {
            item {
                CommandGroupHeader(
                    title = stringResource(R.string.search_live_channels_title),
                    count = channels.size,
                    horizontalPadding = horizontalPadding,
                    onViewAll = onViewAllChannels
                )
            }
            items(channels.take(6), key = { "live_${it.id}" }) { channel ->
                Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                    ChannelRow(
                        channel = channel,
                        isSelected = false,
                        onClick = { onChannelClick(channel) }
                    )
                }
            }
        }

        // 2. MOVIES SHELF
        if (movies.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CommandGroupHeader(
                        title = stringResource(R.string.nav_movies),
                        count = movies.size,
                        horizontalPadding = horizontalPadding,
                        onViewAll = onViewAllMovies
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(movies.take(15), key = { "mv_${it.id}" }) { movie ->
                            val rating = if (movie.rating > 0) String.format(java.util.Locale.US, "%.1f", movie.rating) else null
                            MobilePosterCardWithTag(
                                title = movie.name,
                                posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                rating = rating,
                                year = movie.releaseDate?.take(4),
                                onClick = { onMovieClick(movie) },
                                isFavorite = movie.isFavorite,
                                onToggleFavorite = { onToggleMovieFavorite(movie) }
                            )
                        }
                    }
                }
            }
        }

        // 3. SERIES SHELF
        if (series.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CommandGroupHeader(
                        title = stringResource(R.string.nav_series),
                        count = series.size,
                        horizontalPadding = horizontalPadding,
                        onViewAll = onViewAllSeries
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = horizontalPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(series.take(15), key = { "sr_${it.id}" }) { s ->
                            val rating = if (s.rating > 0) String.format(java.util.Locale.US, "%.1f", s.rating) else null
                            MobilePosterCardWithTag(
                                title = s.name,
                                posterUrl = s.cover ?: s.backdropUrl,
                                rating = rating,
                                year = s.releaseDate?.take(4),
                                onClick = { onSeriesClick(s) },
                                isFavorite = s.isFavorite,
                                onToggleFavorite = { onToggleSeriesFavorite(s) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandGroupHeader(
    title: String,
    count: Int,
    horizontalPadding: Dp,
    onViewAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp
            )
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AppColors.BrandMuted
            ) {
                Text(
                    text = "$count",
                    color = AppColors.Brand,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        Surface(
            onClick = onViewAll,
            shape = RoundedCornerShape(14.dp),
            color = AppColors.Surface,
            border = BorderStroke(1.dp, AppColors.Outline)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = stringResource(R.string.action_show_all),
                    color = AppColors.Brand,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun CommandMoviesGridView(
    movies: List<Movie>,
    isPortrait: Boolean,
    horizontalPadding: Dp,
    onMovieClick: (Movie) -> Unit,
    onToggleFavorite: (Movie) -> Unit
) {
    LazyVerticalGrid(
        columns = if (isPortrait) GridCells.Fixed(3) else GridCells.Adaptive(124.dp),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(movies, key = { it.id }) { movie ->
            val rating = if (movie.rating > 0) String.format(java.util.Locale.US, "%.1f", movie.rating) else null
            MobilePosterCardWithTag(
                title = movie.name,
                posterUrl = movie.streamIcon ?: movie.backdropUrl,
                rating = rating,
                year = movie.releaseDate?.take(4),
                onClick = { onMovieClick(movie) },
                isFavorite = movie.isFavorite,
                onToggleFavorite = { onToggleFavorite(movie) }
            )
        }
    }
}

@Composable
private fun CommandSeriesGridView(
    series: List<Series>,
    isPortrait: Boolean,
    horizontalPadding: Dp,
    onSeriesClick: (Series) -> Unit,
    onToggleFavorite: (Series) -> Unit
) {
    LazyVerticalGrid(
        columns = if (isPortrait) GridCells.Fixed(3) else GridCells.Adaptive(124.dp),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(series, key = { it.id }) { s ->
            val rating = if (s.rating > 0) String.format(java.util.Locale.US, "%.1f", s.rating) else null
            MobilePosterCardWithTag(
                title = s.name,
                posterUrl = s.cover ?: s.backdropUrl,
                rating = rating,
                year = s.releaseDate?.take(4),
                onClick = { onSeriesClick(s) },
                isFavorite = s.isFavorite,
                onToggleFavorite = { onToggleFavorite(s) }
            )
        }
    }
}

@Composable
private fun CommandChannelsListView(
    channels: List<LiveStream>,
    horizontalPadding: Dp,
    onChannelClick: (LiveStream) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(channels, key = { it.id }) { channel ->
            ChannelRow(
                channel = channel,
                isSelected = false,
                onClick = { onChannelClick(channel) }
            )
        }
    }
}

@Composable
private fun CommandLoadingState() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                color = AppColors.Brand,
                strokeWidth = 3.dp,
                modifier = Modifier.size(38.dp)
            )
            Text(
                text = stringResource(R.string.tv_search_searching),
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun CommandNoResultsState(
    query: String,
    onReset: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AppColors.BrandMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SearchOff,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = stringResource(R.string.tv_search_no_match, query.trim()),
                color = AppColors.TextPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.tv_search_try_different_hint),
                color = AppColors.TextSecondary,
                fontSize = 12.5.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            MobileSecondaryButton(
                text = stringResource(R.string.action_clear),
                icon = Icons.Default.Close,
                onClick = onReset
            )
        }
    }
}
