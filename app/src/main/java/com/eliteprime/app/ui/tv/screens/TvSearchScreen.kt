package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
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

private enum class TvKeyboardMode {
    ARABIC,
    ENGLISH,
    NUMBERS
}

private val ARABIC_KEYS = listOf(
    "ا", "ب", "ت", "ث", "ج", "ح", "خ",
    "د", "ذ", "ر", "ز", "س", "ش", "ص",
    "ض", "ط", "ظ", "ع", "غ", "ف", "ق",
    "ك", "ل", "م", "ن", "ه", "و", "ي",
    "أ", "إ", "ة", "ى", "ء", "ئ", "ؤ"
)

private val ENGLISH_KEYS = listOf(
    "A", "B", "C", "D", "E", "F", "G",
    "H", "I", "J", "K", "L", "M", "N",
    "O", "P", "Q", "R", "S", "T", "U",
    "V", "W", "X", "Y", "Z", "1", "2",
    "3", "4", "5", "6", "7", "8", "9"
)

private val NUMBER_KEYS = listOf(
    "1", "2", "3", "4", "5", "6", "7",
    "8", "9", "0", "+", "-", ":", "/",
    "4K", "HD", "FHD", "MAX", "PRO", "VIP", "TV"
)

@Composable
fun TvSearchScreen(
    onBack: () -> Unit,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onChannelClick: (LiveStream) -> Unit,
    initialQuery: String? = null,
    initialFilter: SearchResultFilter = SearchResultFilter.ALL,
    onNavigateToHome: () -> Unit = onBack,
    onNavigateToLive: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel()
) {
    LaunchedEffect(initialQuery, initialFilter) {
        viewModel.applyInitialSearch(initialQuery, initialFilter)
    }
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()
    val selectedFilter = uiState.activeFilter
    val gridState = rememberLazyGridState()

    var keyboardMode by rememberSaveable {
        val appLang = AppCompatDelegate.getApplicationLocales()[0]?.language ?: java.util.Locale.getDefault().language
        mutableStateOf(
            if (appLang.equals("ar", ignoreCase = true)) TvKeyboardMode.ARABIC else TvKeyboardMode.ENGLISH
        )
    }
    val firstKeyFocusRequester = remember { FocusRequester() }
    val firstResultFocusRequester = remember { FocusRequester() }

    val totalResultsCount = uiState.movies.size + uiState.series.size + uiState.channels.size

    val activeFilterCount = when (selectedFilter) {
        SearchResultFilter.ALL -> totalResultsCount
        SearchResultFilter.MOVIES -> uiState.movies.size
        SearchResultFilter.SERIES -> uiState.series.size
        SearchResultFilter.LIVE_TV -> uiState.channels.size
    }

    BackHandler { onBack() }

    // Focus the built-in TV keyboard first so the Android system IME does NOT pop up and hide the screen
    LaunchedEffect(Unit) {
        delay(180)
        runCatching { firstKeyFocusRequester.requestFocus() }
    }

    LaunchedEffect(selectedFilter, query) {
        runCatching { gridState.scrollToItem(0) }
    }

    val panelBrush = remember {
        Brush.verticalGradient(listOf(SearchTvTheme.PanelTop, SearchTvTheme.PanelBottom))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SearchTvTheme.Background)
    ) {
        // Full-Height Dual-Pane 1st-Class TV Search Layout
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // =========================================================================
            // LEFT PANE (33%): SEARCH INPUT, ON-SCREEN TV KEYBOARD & CATEGORY FILTERS
            // =========================================================================
            Column(
                modifier = Modifier
                    .weight(0.33f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(panelBrush)
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                // 1. Header with Back Button & Title
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        var isBackFocused by remember { mutableStateOf(false) }
                        TvSurfaceCard(
                            onClick = onBack,
                            modifier = Modifier
                                .size(34.dp)
                                .onFocusChanged { isBackFocused = it.isFocused },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Color.White.copy(alpha = 0.07f),
                                focusedContainerColor = SearchTvTheme.PrimaryTeal
                            ),
                            border = ClickableSurfaceDefaults.border(
                                border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))),
                                focusedBorder = Border(BorderStroke(2.dp, Color.White))
                            )
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.generic_back),
                                    tint = if (isBackFocused) Color(0xFF080A0F) else Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = stringResource(R.string.tv_search_title),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.tv_search_subtitle),
                                color = SearchTvTheme.TextMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (query.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .background(Color(0x1F00E5FF), RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.tv_search_results_count, totalResultsCount),
                                color = SearchTvTheme.AccentCyan,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // 2. Compact 42.dp Search Input Box (Avoids Material3 56.dp min-height overflow)
                var isInputFocused by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (isInputFocused) Color(0xFF090C12) else Color(0xFF0B0F17))
                        .border(
                            width = if (isInputFocused) 1.5.dp else 1.dp,
                            color = if (isInputFocused) SearchTvTheme.PrimaryTeal else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(11.dp)
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = if (isInputFocused) SearchTvTheme.AccentCyan else SearchTvTheme.TextMuted,
                        modifier = Modifier.size(17.dp)
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.tv_search_input_placeholder),
                                color = SearchTvTheme.TextMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { viewModel.onQueryChange(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isInputFocused = it.isFocused },
                            textStyle = TextStyle(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            ),
                            cursorBrush = SolidColor(SearchTvTheme.AccentCyan),
                            keyboardOptions = KeyboardOptions(
                                hintLocales = LocaleList(Locale("ar"), Locale("en"))
                            ),
                            singleLine = true
                        )
                    }
                }

                // 3. On-Screen TV Keyboard Controls (Action Row + Character Grid)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    TvSearchKeyActionBtn(
                        label = stringResource(R.string.tv_key_space),
                        icon = Icons.Default.SpaceBar,
                        modifier = Modifier.weight(1.2f),
                        onClick = { viewModel.onQueryChange("$query ") }
                    )
                    TvSearchKeyActionBtn(
                        label = stringResource(R.string.tv_key_del),
                        icon = Icons.AutoMirrored.Filled.Backspace,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (query.isNotEmpty()) {
                                viewModel.onQueryChange(query.dropLast(1))
                            }
                        }
                    )
                    TvSearchKeyActionBtn(
                        label = stringResource(R.string.tv_key_clear),
                        icon = Icons.Default.DeleteSweep,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.onQueryChange("") }
                    )
                    TvSearchKeyActionBtn(
                        label = when (keyboardMode) {
                            TvKeyboardMode.ARABIC -> "EN"
                            TvKeyboardMode.ENGLISH -> "123"
                            TvKeyboardMode.NUMBERS -> "عربي"
                        },
                        isAccent = true,
                        modifier = Modifier.weight(0.9f),
                        onClick = {
                            keyboardMode = when (keyboardMode) {
                                TvKeyboardMode.ARABIC -> TvKeyboardMode.ENGLISH
                                TvKeyboardMode.ENGLISH -> TvKeyboardMode.NUMBERS
                                TvKeyboardMode.NUMBERS -> TvKeyboardMode.ARABIC
                            }
                        }
                    )
                }

                // 7-Column On-Screen Character Grid (5 rows = 35 keys)
                val activeKeys = remember(keyboardMode) {
                    when (keyboardMode) {
                        TvKeyboardMode.ARABIC -> ARABIC_KEYS
                        TvKeyboardMode.ENGLISH -> ENGLISH_KEYS
                        TvKeyboardMode.NUMBERS -> NUMBER_KEYS
                    }
                }

                val keyboardLayoutDirection = if (keyboardMode == TvKeyboardMode.ARABIC) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                }

                CompositionLocalProvider(LocalLayoutDirection provides keyboardLayoutDirection) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        activeKeys.chunked(7).forEachIndexed { rowIndex, rowKeys ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                rowKeys.forEachIndexed { colIndex, keyLabel ->
                                    val isFirstKey = rowIndex == 0 && colIndex == 0
                                    TvSearchCharKey(
                                        label = keyLabel,
                                        modifier = Modifier
                                            .weight(1f)
                                            .then(
                                                if (isFirstKey) Modifier.focusRequester(firstKeyFocusRequester)
                                                else Modifier
                                            ),
                                        onClick = {
                                            viewModel.onQueryChange(query + keyLabel)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // 4. Category Filter Grid (2x2) directly below the keyboard
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TvSearchFilterButton(
                            label = stringResource(R.string.live_scope_all),
                            count = totalResultsCount,
                            icon = Icons.Default.Apps,
                            isSelected = selectedFilter == SearchResultFilter.ALL,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { viewModel.setFilter(SearchResultFilter.ALL) }
                        )
                        TvSearchFilterButton(
                            label = stringResource(R.string.nav_movies),
                            count = uiState.movies.size,
                            icon = Icons.Default.Movie,
                            isSelected = selectedFilter == SearchResultFilter.MOVIES,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { viewModel.setFilter(SearchResultFilter.MOVIES) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TvSearchFilterButton(
                            label = stringResource(R.string.nav_series),
                            count = uiState.series.size,
                            icon = Icons.Default.VideoLibrary,
                            isSelected = selectedFilter == SearchResultFilter.SERIES,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { viewModel.setFilter(SearchResultFilter.SERIES) }
                        )
                        TvSearchFilterButton(
                            label = stringResource(R.string.nav_live_short),
                            count = uiState.channels.size,
                            icon = Icons.Default.LiveTv,
                            isSelected = selectedFilter == SearchResultFilter.LIVE_TV,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            onClick = { viewModel.setFilter(SearchResultFilter.LIVE_TV) }
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
            }

            // =========================================================================
            // RIGHT PANE (67%): FULL-HEIGHT TOP-ALIGNED INSTANT RESULTS GRID
            // =========================================================================
            Column(
                modifier = Modifier
                    .weight(0.67f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(18.dp))
                    .background(panelBrush)
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
            ) {
                // Top Results Header Bar — Always at the very top of the screen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .background(Color.White.copy(alpha = 0.03f))
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(SearchTvTheme.AccentCyan)
                        )
                        Text(
                            text = if (query.trim().length < 2) {
                                stringResource(R.string.tv_search_quick_suggestions)
                            } else {
                                when (selectedFilter) {
                                    SearchResultFilter.ALL -> stringResource(R.string.tv_search_header_all, query.trim())
                                    SearchResultFilter.MOVIES -> stringResource(R.string.tv_search_header_movies, query.trim())
                                    SearchResultFilter.SERIES -> stringResource(R.string.tv_search_header_series, query.trim())
                                    SearchResultFilter.LIVE_TV -> stringResource(R.string.tv_search_header_live, query.trim())
                                }
                            },
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (query.trim().length >= 2) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = SearchTvTheme.AccentCyan,
                                    strokeWidth = 2.dp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .background(Color(0x1F00E5FF), RoundedCornerShape(8.dp))
                                    .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.tv_search_results_count, activeFilterCount),
                                    color = SearchTvTheme.AccentCyan,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                // Content Body: Content Type Filters, Loading, Empty State, or Full-Height 4-Column Results Grid
                when {
                    query.trim().length < 2 -> {
                        // Content Type Selector in place of shortcuts so user can choose type before searching
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = SearchTvTheme.AccentCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.tv_search_pick_type_title),
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = stringResource(R.string.tv_search_pick_type_desc),
                                        color = SearchTvTheme.TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            // 2x2 Grid of Content Types
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    TvSearchTypeSelectionCard(
                                        title = stringResource(R.string.tv_search_type_all_title),
                                        subtitle = stringResource(R.string.tv_search_type_all_sub),
                                        icon = Icons.Default.Apps,
                                        isSelected = selectedFilter == SearchResultFilter.ALL,
                                        onClick = { viewModel.setFilter(SearchResultFilter.ALL) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    TvSearchTypeSelectionCard(
                                        title = stringResource(R.string.tv_search_type_movies_title),
                                        subtitle = stringResource(R.string.tv_search_type_movies_sub),
                                        icon = Icons.Default.Movie,
                                        isSelected = selectedFilter == SearchResultFilter.MOVIES,
                                        onClick = { viewModel.setFilter(SearchResultFilter.MOVIES) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    TvSearchTypeSelectionCard(
                                        title = stringResource(R.string.tv_search_type_series_title),
                                        subtitle = stringResource(R.string.tv_search_type_series_sub),
                                        icon = Icons.Default.VideoLibrary,
                                        isSelected = selectedFilter == SearchResultFilter.SERIES,
                                        onClick = { viewModel.setFilter(SearchResultFilter.SERIES) },
                                        modifier = Modifier.weight(1f)
                                    )
                                    TvSearchTypeSelectionCard(
                                        title = stringResource(R.string.tv_search_type_live_title),
                                        subtitle = stringResource(R.string.tv_search_type_live_sub),
                                        icon = Icons.Default.LiveTv,
                                        isSelected = selectedFilter == SearchResultFilter.LIVE_TV,
                                        onClick = { viewModel.setFilter(SearchResultFilter.LIVE_TV) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            // Hint banner below
                            Surface(
                                color = Color.White.copy(alpha = 0.04f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Keyboard,
                                        contentDescription = null,
                                        tint = SearchTvTheme.PrimaryTeal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.tv_search_keyboard_hint),
                                        color = Color.White.copy(alpha = 0.8f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    uiState.isLoading && totalResultsCount == 0 -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = SearchTvTheme.AccentCyan,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = stringResource(R.string.tv_search_searching),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    activeFilterCount == 0 -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x1400E5FF))
                                        .border(1.dp, Color(0x3300E5FF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SearchOff,
                                        contentDescription = null,
                                        tint = SearchTvTheme.AccentCyan,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.tv_search_no_match, query.trim()),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.5.sp
                                )
                                Text(
                                    text = if (totalResultsCount > 0 && selectedFilter != SearchResultFilter.ALL) {
                                        stringResource(R.string.tv_search_other_sections_hint, totalResultsCount)
                                    } else {
                                        stringResource(R.string.tv_search_try_different_hint)
                                    },
                                    color = SearchTvTheme.TextMuted,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        val showMovies = (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.MOVIES) && uiState.movies.isNotEmpty()
                        val showSeries = (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.SERIES) && uiState.series.isNotEmpty()
                        val showChannels = (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.LIVE_TV) && uiState.channels.isNotEmpty()

                        // Full-Height 4-Column Instant Results Grid starting at the VERY TOP of the pane
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(18.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (showMovies) {
                                if (selectedFilter == SearchResultFilter.ALL) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        TvSearchSectionHeader(
                                            title = stringResource(R.string.nav_movies),
                                            count = uiState.movies.size,
                                            icon = Icons.Default.Movie
                                        )
                                    }
                                }
                                itemsIndexed(
                                    items = uiState.movies,
                                    key = { _, movie -> "srch_mv_${movie.id}" }
                                ) { index, movie ->
                                    TvSearchVodPosterCard(
                                        title = cleanStreamName(movie.name),
                                        rawTitle = movie.name,
                                        posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                        rating = movie.rating,
                                        badgeText = stringResource(R.string.badge_movie),
                                        isFavorite = movie.isFavorite,
                                        modifier = if (index == 0) Modifier.focusRequester(firstResultFocusRequester) else Modifier,
                                        onClick = { onMovieClick(movie) },
                                        onLongClick = { viewModel.toggleFavorite(movie) }
                                    )
                                }
                            }

                            if (showSeries) {
                                if (selectedFilter == SearchResultFilter.ALL) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        TvSearchSectionHeader(
                                            title = stringResource(R.string.nav_series),
                                            count = uiState.series.size,
                                            icon = Icons.Default.VideoLibrary
                                        )
                                    }
                                }
                                itemsIndexed(
                                    items = uiState.series,
                                    key = { _, series -> "srch_sr_${series.id}" }
                                ) { index, series ->
                                    TvSearchVodPosterCard(
                                        title = cleanStreamName(series.name),
                                        rawTitle = series.name,
                                        posterUrl = series.cover ?: series.backdropUrl,
                                        rating = series.rating,
                                        badgeText = stringResource(R.string.badge_series),
                                        isFavorite = series.isFavorite,
                                        modifier = if (!showMovies && index == 0) Modifier.focusRequester(firstResultFocusRequester) else Modifier,
                                        onClick = { onSeriesClick(series) },
                                        onLongClick = { viewModel.toggleFavorite(series) }
                                    )
                                }
                            }

                            if (showChannels) {
                                if (selectedFilter == SearchResultFilter.ALL) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        TvSearchSectionHeader(
                                            title = stringResource(R.string.my_area_live_channels),
                                            count = uiState.channels.size,
                                            icon = Icons.Default.LiveTv
                                        )
                                    }
                                }
                                itemsIndexed(
                                    items = uiState.channels,
                                    key = { _, ch -> "srch_ch_${ch.id}" }
                                ) { index, channel ->
                                    TvSearchLiveChannelCard(
                                        channel = channel,
                                        modifier = if (!showMovies && !showSeries && index == 0) Modifier.focusRequester(firstResultFocusRequester) else Modifier,
                                        onClick = { onChannelClick(channel) },
                                        onLongClick = { viewModel.toggleFavorite(channel) }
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
private fun TvSearchCharKey(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isLite = DeviceRenderProfile.isLiteMode()

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .height(29.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isLite) 1.0f else 1.08f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(7.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.07f),
            focusedContainerColor = SearchTvTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))),
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (isFocused) Color(0xFF080A0F) else Color.White,
                fontSize = if (label.length > 1) 9.5.sp else 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TvSearchKeyActionBtn(
    label: String,
    icon: ImageVector? = null,
    isAccent: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isLite = DeviceRenderProfile.isLiteMode()

    val containerBg = when {
        isFocused -> SearchTvTheme.PrimaryTeal
        isAccent -> Color(0x2600E5FF)
        else -> Color.White.copy(alpha = 0.09f)
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .height(32.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isLite) 1.0f else 1.05f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerBg,
            focusedContainerColor = SearchTvTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    1.dp,
                    if (isAccent) Color(0x5900E5FF) else Color.White.copy(alpha = 0.10f)
                )
            ),
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isFocused) Color(0xFF080A0F) else Color.White,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = when {
                    isFocused -> Color(0xFF080A0F)
                    isAccent -> SearchTvTheme.AccentCyan
                    else -> Color.White
                },
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TvSearchFilterButton(
    label: String,
    count: Int,
    icon: ImageVector,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isLite = DeviceRenderProfile.isLiteMode()

    val containerBg = when {
        isFocused -> SearchTvTheme.PrimaryTeal
        isSelected -> Color(0x2900E5FF)
        else -> Color.White.copy(alpha = 0.06f)
    }

    val contentColor = when {
        isFocused -> Color(0xFF080A0F)
        isSelected -> Color.White
        else -> Color(0xFFCBD5E1)
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .height(38.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isLite) 1.0f else 1.03f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(11.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerBg,
            focusedContainerColor = SearchTvTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isSelected) {
                Border(BorderStroke(1.5.dp, Color(0x8000E5FF)))
            } else {
                Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)))
            },
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    fontSize = 12.sp,
                    fontWeight = if (isFocused || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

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
                    .padding(horizontal = 6.dp, vertical = 2.dp)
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
private fun TvSearchTypeSelectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(220),
        label = "typeCardScale"
    )

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(105.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) {
                SearchTvTheme.PrimaryTeal
            } else if (isSelected) {
                Color(0xFF142E35)
            } else {
                Color(0xFF121722)
            },
            focusedContainerColor = SearchTvTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.5.dp, SearchTvTheme.AccentCyan)),
            border = Border(
                BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) SearchTvTheme.PrimaryTeal else Color.White.copy(alpha = 0.12f)
                )
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = if (isFocused) Color.Black.copy(alpha = 0.2f) else {
                    if (isSelected) SearchTvTheme.PrimaryTeal.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f)
                },
                shape = CircleShape,
                modifier = Modifier.size(48.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isFocused) Color.Black else {
                            if (isSelected) SearchTvTheme.PrimaryTeal else Color.White
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        color = if (isFocused) Color(0xFF080B10) else Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isSelected) {
                        Surface(
                            color = if (isFocused) Color.Black else SearchTvTheme.PrimaryTeal,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.tv_search_selected),
                                color = if (isFocused) SearchTvTheme.PrimaryTeal else Color.Black,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = if (isFocused) Color(0xFF14202B) else SearchTvTheme.TextMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TvQuickSuggestionCard(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.06f),
            focusedContainerColor = SearchTvTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))),
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = if (isFocused) Color(0xFF080A0F) else SearchTvTheme.AccentCyan,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (isFocused) Color(0xFF080A0F) else Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TvSearchFeatureTipCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x1F00E5FF)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SearchTvTheme.AccentCyan,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )
            Text(
                text = subtitle,
                color = SearchTvTheme.TextMuted,
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
private fun TvSearchSectionHeader(
    title: String,
    count: Int,
    icon: ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
            fontSize = 14.5.sp
        )
        Text(
            text = "($count)",
            color = SearchTvTheme.AccentCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun TvSearchVodPosterCard(
    title: String,
    rawTitle: String? = null,
    posterUrl: String?,
    rating: Double?,
    badgeText: String,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val qualityTag = remember(rawTitle) {
        if (!rawTitle.isNullOrBlank()) extractQualityTag(rawTitle) else null
    }
    val languageTag = remember(rawTitle) {
        if (!rawTitle.isNullOrBlank()) extractLanguageTag(rawTitle) else null
    }

    val imageRequest = remember(posterUrl) {
        ImageRequest.Builder(context)
            .data(posterUrl)
            .size(Size(320, 480))
            .precision(Precision.INEXACT)
            .build()
    }

    TvSurfaceCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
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
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(Color(0xFF101622))
            ) {
                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) },
                    error = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) }
                )

                // Type badge & 4K Ultra HD Badge / Quality Tag top-start
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QualityBadge(
                        qualityTag = qualityTag,
                        modifier = Modifier.padding(start = 5.dp, top = 5.dp)
                    )

                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp, start = if (qualityTag == null) 5.dp else 0.dp)
                            .background(Color(0xCC0B0E14), RoundedCornerShape(6.dp))
                            .border(0.5.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = SearchTvTheme.AccentCyan,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                // Rating badge top-right
                rating?.takeIf { it > 0.0 }?.let { r ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .background(Color(0xD90B0E14), RoundedCornerShape(6.dp))
                            .border(0.5.dp, Color(0x66FFC107), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "★ %.1f", r),
                            color = SearchTvTheme.StarGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                if (isFavorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(7.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC0B0E14)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = SearchTvTheme.StarGold,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            // Always-visible high-contrast bottom title bar with static language tag
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(if (isFocused) SearchTvTheme.PrimaryTeal else SearchTvTheme.CardTitleBg),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (languageTag != null) 36.dp else 8.dp,
                            end = 8.dp,
                            top = 4.dp,
                            bottom = 4.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (isFocused) Color(0xFF080A0F) else SearchTvTheme.TextWhite,
                        fontSize = 13.sp,
                        fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                        maxLines = if (isFocused) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        lineHeight = 15.5.sp,
                        modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                    )
                }

                // Static Language Tag anchored to bottom-start corner with inverted curvature
                if (languageTag != null) {
                    Surface(
                        color = Color(0xFFFF6D00),
                        shape = RoundedCornerShape(bottomStart = 14.dp, topEnd = 10.dp),
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) {
                        Text(
                            text = languageTag,
                            color = Color.Black,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSearchLiveChannelCard(
    channel: LiveStream,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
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
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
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
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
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
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF182030))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(if (isFocused) SearchTvTheme.PrimaryTeal else SearchTvTheme.CardTitleBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cleanStreamName(channel.name),
                    color = if (isFocused) Color(0xFF080A0F) else SearchTvTheme.TextWhite,
                    fontSize = 12.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    lineHeight = 14.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
                )
            }
        }
    }
}
