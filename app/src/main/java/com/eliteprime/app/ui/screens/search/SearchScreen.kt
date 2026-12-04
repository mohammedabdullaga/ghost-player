package com.eliteprime.app.ui.screens.search

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.intl.Locale as ComposeLocale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.util.isTelevisionDevice

private object SearchTheme {
    val Background = Color(0xFF090D14)
    val CardBackground = Color(0xFF131924)
    val FieldBackground = Color(0xFF121722)
    val CyanAccent = Color(0xFF00E5FF)
    val TextMuted = Color(0xFFA0A7B5)
    val BorderSubtle = Color(0x22FFFFFF)
}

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
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()
    val selectedFilter = uiState.activeFilter
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val isTv = LocalContext.current.isTelevisionDevice()
    val configuration = LocalConfiguration.current
    val isPortrait = !isTv && (configuration.orientation == Configuration.ORIENTATION_PORTRAIT)
    val accentColor = if (isTv) AppColors.ArenaOrange else SearchTheme.CyanAccent
    val horizontalPadding = if (isPortrait) 16.dp else 28.dp

    val totalResultsCount = uiState.movies.size + uiState.series.size + uiState.channels.size

    LaunchedEffect(Unit) {
        if (isTv) {
            focusRequester.requestFocus()
        }
    }

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isTv) Modifier.statusBarsPadding() else Modifier)
        ) {
            // 1. TOP HEADER & SEARCH BAR
            if (isTv) {
                TvSearchHeader(
                    query = query,
                    onQueryChange = { viewModel.onQueryChange(it) },
                    focusRequester = focusRequester,
                    accentColor = accentColor,
                    onBack = onBack,
                    onSearchAction = {
                        keyboardController?.hide()
                        viewModel.onSearchSubmitted()
                    },
                    selectedFilter = selectedFilter
                )
            } else {
                MobileSearchHeader(
                    query = query,
                    onQueryChange = { viewModel.onQueryChange(it) },
                    focusRequester = focusRequester,
                    accentColor = accentColor,
                    onBack = onBack,
                    onSearchAction = {
                        keyboardController?.hide()
                        viewModel.onSearchSubmitted()
                    },
                    selectedFilter = selectedFilter
                )
            }

            // 2. CATEGORY FILTER CHIPS (Always visible immediately upon entering search)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                item {
                    SearchFilterChip(
                        label = stringResource(R.string.live_scope_all),
                        count = totalResultsCount,
                        icon = Icons.Default.AllInclusive,
                        isActive = selectedFilter == SearchResultFilter.ALL,
                        accentColor = accentColor,
                        onClick = { viewModel.setFilter(SearchResultFilter.ALL) }
                    )
                }
                item {
                    SearchFilterChip(
                        label = stringResource(R.string.filter_movies),
                        count = uiState.movies.size,
                        icon = Icons.Default.Movie,
                        isActive = selectedFilter == SearchResultFilter.MOVIES,
                        accentColor = accentColor,
                        onClick = { viewModel.setFilter(SearchResultFilter.MOVIES) }
                    )
                }
                item {
                    SearchFilterChip(
                        label = stringResource(R.string.filter_series),
                        count = uiState.series.size,
                        icon = Icons.Default.VideoLibrary,
                        isActive = selectedFilter == SearchResultFilter.SERIES,
                        accentColor = accentColor,
                        onClick = { viewModel.setFilter(SearchResultFilter.SERIES) }
                    )
                }
                item {
                    SearchFilterChip(
                        label = stringResource(R.string.generic_live),
                        count = uiState.channels.size,
                        icon = Icons.Default.Tv,
                        isActive = selectedFilter == SearchResultFilter.LIVE_TV,
                        accentColor = accentColor,
                        onClick = { viewModel.setFilter(SearchResultFilter.LIVE_TV) }
                    )
                }
            }

            // 3. SEARCH RESULTS CONTENT AREA
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    query.isBlank() -> {
                        ModernIdleState(
                            selectedFilter = selectedFilter,
                            onSelectFilter = { filter ->
                                viewModel.setFilter(filter)
                            }
                        )
                    }
                    uiState.isLoading -> {
                        ModernLoadingState(accentColor = accentColor)
                    }
                    totalResultsCount == 0 -> {
                        ModernNoResultsState(query = query)
                    }
                    else -> {
                        when (selectedFilter) {
                            SearchResultFilter.ALL -> {
                                SearchAllResultsView(
                                    movies = uiState.movies,
                                    series = uiState.series,
                                    channels = uiState.channels,
                                    accentColor = accentColor,
                                    isPortrait = isPortrait,
                                    horizontalPadding = horizontalPadding,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    onChannelClick = onChannelClick,
                                    onViewAllMovies = { viewModel.setFilter(SearchResultFilter.MOVIES) },
                                    onViewAllSeries = { viewModel.setFilter(SearchResultFilter.SERIES) },
                                    onViewAllChannels = { viewModel.setFilter(SearchResultFilter.LIVE_TV) },
                                    onToggleMovieFavorite = { viewModel.toggleFavorite(it) },
                                    onToggleSeriesFavorite = { viewModel.toggleFavorite(it) }
                                )
                            }
                            SearchResultFilter.MOVIES -> {
                                MoviesGridView(
                                    movies = uiState.movies,
                                    isPortrait = isPortrait,
                                    horizontalPadding = horizontalPadding,
                                    onMovieClick = onMovieClick,
                                    onToggleFavorite = { viewModel.toggleFavorite(it) }
                                )
                            }
                            SearchResultFilter.SERIES -> {
                                SeriesGridView(
                                    series = uiState.series,
                                    isPortrait = isPortrait,
                                    horizontalPadding = horizontalPadding,
                                    onSeriesClick = onSeriesClick,
                                    onToggleFavorite = { viewModel.toggleFavorite(it) }
                                )
                            }
                            SearchResultFilter.LIVE_TV -> {
                                ChannelsListView(
                                    channels = uiState.channels,
                                    horizontalPadding = horizontalPadding,
                                    onChannelClick = onChannelClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// MOBILE SEARCH HEADER (Integrated Back + Modern Search Box)
// -------------------------------------------------------------
@Composable
private fun MobileSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    accentColor: Color,
    onBack: () -> Unit,
    onSearchAction: () -> Unit,
    selectedFilter: SearchResultFilter = SearchResultFilter.ALL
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Back Button with subtle glass container
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(42.dp)
                .background(Color.White.copy(alpha = 0.08f), CircleShape)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        // Modern Pill Search Box
        Box(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(SearchTheme.FieldBackground)
                .border(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) accentColor else Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(23.dp)
                )
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = if (isFocused || query.isNotEmpty()) accentColor else SearchTheme.TextMuted,
                    modifier = Modifier.size(20.dp)
                )

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = searchPlaceholder,
                            color = SearchTheme.TextMuted,
                            fontSize = 13.sp,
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
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(accentColor),
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Search,
                            hintLocales = LocaleList(ComposeLocale("ar"), ComposeLocale("en"))
                        ),
                        keyboardActions = KeyboardActions(onSearch = { onSearchAction() })
                    )
                }

                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// TV SEARCH HEADER
// -------------------------------------------------------------
@Composable
private fun TvSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    focusRequester: FocusRequester,
    accentColor: Color,
    onBack: () -> Unit,
    onSearchAction: () -> Unit,
    selectedFilter: SearchResultFilter = SearchResultFilter.ALL
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TvSurface(
                onClick = onBack,
                modifier = Modifier.size(42.dp),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Black.copy(alpha = 0.45f),
                    focusedContainerColor = Color.White
                ),
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, Color.White))
                )
            ) {
                var isFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onFocusChanged { isFocused = it.isFocused },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = if (isFocused) Color.Black else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                placeholder = {
                    Text(
                        text = when (selectedFilter) {
                            SearchResultFilter.ALL -> stringResource(R.string.search_placeholder)
                            SearchResultFilter.MOVIES -> stringResource(R.string.search_movies_short_hint)
                            SearchResultFilter.SERIES -> stringResource(R.string.search_series_short_hint)
                            SearchResultFilter.LIVE_TV -> stringResource(R.string.search_live_short_hint)
                        },
                        color = Color.White.copy(alpha = 0.5f)
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = accentColor)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Default.Clear, contentDescription = null, tint = Color.White)
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Search,
                    hintLocales = LocaleList(ComposeLocale("ar"), ComposeLocale("en"))
                ),
                keyboardActions = KeyboardActions(onSearch = { onSearchAction() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedContainerColor = SearchTheme.FieldBackground,
                    unfocusedContainerColor = SearchTheme.FieldBackground,
                    cursorColor = accentColor
                )
            )
        }
    }
}

// -------------------------------------------------------------
// FILTER CHIP
// -------------------------------------------------------------
@Composable
private fun SearchFilterChip(
    label: String,
    count: Int,
    icon: ImageVector,
    isActive: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (isActive) accentColor.copy(alpha = 0.16f) else SearchTheme.CardBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) accentColor else Color.White.copy(alpha = 0.1f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = if (isActive) accentColor else SearchTheme.TextMuted
            )
            Text(
                text = label,
                color = if (isActive) Color.White else SearchTheme.TextMuted,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isActive) accentColor.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = count.toString(),
                        color = if (isActive) accentColor else Color.White.copy(alpha = 0.6f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// ALL RESULTS VIEW (Categorized Shelves)
// -------------------------------------------------------------
@Composable
private fun SearchAllResultsView(
    movies: List<Movie>,
    series: List<Series>,
    channels: List<LiveStream>,
    accentColor: Color,
    isPortrait: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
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
        contentPadding = PaddingValues(top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. MOVIES SHELF
        if (movies.isNotEmpty()) {
            item {
                SectionHeaderWithAction(
                    title = stringResource(R.string.nav_movies),
                    count = movies.size,
                    accentColor = accentColor,
                    horizontalPadding = horizontalPadding,
                    onViewAll = onViewAllMovies
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(movies.take(15), key = { it.id }) { movie ->
                        Box(modifier = Modifier.width(if (isPortrait) 115.dp else 135.dp)) {
                            VodPosterCard(
                                movie = movie,
                                onClick = { onMovieClick(movie) },
                                onToggleFavorite = onToggleMovieFavorite
                            )
                        }
                    }
                }
            }
        }

        // 2. SERIES SHELF
        if (series.isNotEmpty()) {
            item {
                SectionHeaderWithAction(
                    title = stringResource(R.string.nav_series),
                    count = series.size,
                    accentColor = accentColor,
                    horizontalPadding = horizontalPadding,
                    onViewAll = onViewAllSeries
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(series.take(15), key = { it.id }) { s ->
                        Box(modifier = Modifier.width(if (isPortrait) 115.dp else 135.dp)) {
                            SeriesPosterCard(
                                series = s,
                                onClick = { onSeriesClick(s) },
                                onToggleFavorite = onToggleSeriesFavorite
                            )
                        }
                    }
                }
            }
        }

        // 3. LIVE TV CHANNELS
        if (channels.isNotEmpty()) {
            item {
                SectionHeaderWithAction(
                    title = stringResource(R.string.search_live_channels_title),
                    count = channels.size,
                    accentColor = accentColor,
                    horizontalPadding = horizontalPadding,
                    onViewAll = onViewAllChannels
                )
            }
            items(channels.take(10), key = { it.id }) { channel ->
                Box(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 3.dp)) {
                    ChannelRow(
                        channel = channel,
                        isSelected = false,
                        onClick = { onChannelClick(channel) }
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// SECTION HEADER WITH "VIEW ALL"
// -------------------------------------------------------------
@Composable
private fun SectionHeaderWithAction(
    title: String,
    count: Int,
    accentColor: Color,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onViewAll: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.1f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = count.toString(),
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { onViewAll() }
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(R.string.action_show_all),
                color = accentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

// -------------------------------------------------------------
// MOVIES GRID VIEW
// -------------------------------------------------------------
@Composable
private fun MoviesGridView(
    movies: List<Movie>,
    isPortrait: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onMovieClick: (Movie) -> Unit,
    onToggleFavorite: (Movie) -> Unit
) {
    LazyVerticalGrid(
        columns = if (isPortrait) GridCells.Fixed(3) else GridCells.Adaptive(130.dp),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(movies, key = { it.id }) { movie ->
            VodPosterCard(
                movie = movie,
                onClick = { onMovieClick(movie) },
                onToggleFavorite = onToggleFavorite
            )
        }
    }
}

// -------------------------------------------------------------
// SERIES GRID VIEW
// -------------------------------------------------------------
@Composable
private fun SeriesGridView(
    series: List<Series>,
    isPortrait: Boolean,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onSeriesClick: (Series) -> Unit,
    onToggleFavorite: (Series) -> Unit
) {
    LazyVerticalGrid(
        columns = if (isPortrait) GridCells.Fixed(3) else GridCells.Adaptive(130.dp),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(series, key = { it.id }) { s ->
            SeriesPosterCard(
                series = s,
                onClick = { onSeriesClick(s) },
                onToggleFavorite = onToggleFavorite
            )
        }
    }
}

// -------------------------------------------------------------
// CHANNELS LIST VIEW
// -------------------------------------------------------------
@Composable
private fun ChannelsListView(
    channels: List<LiveStream>,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    onChannelClick: (LiveStream) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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

// -------------------------------------------------------------
// IDLE STATE (Content Type Filters & Prompts)
// -------------------------------------------------------------
@Composable
private fun ModernIdleState(
    selectedFilter: SearchResultFilter,
    onSelectFilter: (SearchResultFilter) -> Unit
) {
    val (titleText, descText) = when (selectedFilter) {
        SearchResultFilter.ALL -> Pair(
            stringResource(R.string.search_idle_all_title),
            stringResource(R.string.search_idle_all_desc)
        )
        SearchResultFilter.MOVIES -> Pair(
            stringResource(R.string.search_idle_movies_title),
            stringResource(R.string.search_idle_movies_desc)
        )
        SearchResultFilter.SERIES -> Pair(
            stringResource(R.string.search_idle_series_title),
            stringResource(R.string.search_idle_series_desc)
        )
        SearchResultFilter.LIVE_TV -> Pair(
            stringResource(R.string.search_idle_live_title),
            stringResource(R.string.search_idle_live_desc)
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(Color(0xFF00E5FF).copy(alpha = 0.1f), CircleShape)
                    .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when (selectedFilter) {
                        SearchResultFilter.ALL -> Icons.Default.Search
                        SearchResultFilter.MOVIES -> Icons.Default.Movie
                        SearchResultFilter.SERIES -> Icons.Default.VideoLibrary
                        SearchResultFilter.LIVE_TV -> Icons.Default.Tv
                    },
                    contentDescription = null,
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = titleText,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = descText,
                color = SearchTheme.TextMuted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.tv_search_pick_type_title),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 2x2 Grid of Content Type Selection Cards for Mobile
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MobileSearchTypeCard(
                        title = stringResource(R.string.live_scope_all),
                        subtitle = stringResource(R.string.search_type_all_short),
                        icon = Icons.Default.Apps,
                        isSelected = selectedFilter == SearchResultFilter.ALL,
                        onClick = { onSelectFilter(SearchResultFilter.ALL) },
                        modifier = Modifier.weight(1f)
                    )
                    MobileSearchTypeCard(
                        title = stringResource(R.string.nav_movies),
                        subtitle = stringResource(R.string.search_type_movies_short),
                        icon = Icons.Default.Movie,
                        isSelected = selectedFilter == SearchResultFilter.MOVIES,
                        onClick = { onSelectFilter(SearchResultFilter.MOVIES) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MobileSearchTypeCard(
                        title = stringResource(R.string.nav_series),
                        subtitle = stringResource(R.string.search_type_series_short),
                        icon = Icons.Default.VideoLibrary,
                        isSelected = selectedFilter == SearchResultFilter.SERIES,
                        onClick = { onSelectFilter(SearchResultFilter.SERIES) },
                        modifier = Modifier.weight(1f)
                    )
                    MobileSearchTypeCard(
                        title = stringResource(R.string.nav_live_tv),
                        subtitle = stringResource(R.string.search_type_live_short),
                        icon = Icons.Default.LiveTv,
                        isSelected = selectedFilter == SearchResultFilter.LIVE_TV,
                        onClick = { onSelectFilter(SearchResultFilter.LIVE_TV) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileSearchTypeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(68.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) Color(0xFF142E35) else Color.White.copy(alpha = 0.05f),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.10f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        if (isSelected) Color(0xFF00E5FF).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) Color(0xFF00E5FF) else Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = title,
                    color = if (isSelected) Color(0xFF00E5FF) else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// -------------------------------------------------------------
// LOADING STATE
// -------------------------------------------------------------
@Composable
private fun ModernLoadingState(accentColor: Color) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = accentColor,
                strokeWidth = 3.dp,
                modifier = Modifier.size(38.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.search_searching),
                color = SearchTheme.TextMuted,
                fontSize = 13.sp
            )
        }
    }
}

// -------------------------------------------------------------
// NO RESULTS STATE
// -------------------------------------------------------------
@Composable
private fun ModernNoResultsState(query: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(Color.White.copy(alpha = 0.05f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.SearchOff,
                    contentDescription = null,
                    tint = SearchTheme.TextMuted,
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.search_no_results),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.search_no_results_query, query),
                color = SearchTheme.TextMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
