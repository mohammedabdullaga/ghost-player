package com.eliteprime.app.ui.tv.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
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
import com.eliteprime.app.ui.components.GhostAppLogoPlaceholder
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.screens.search.SearchResultFilter
import com.eliteprime.app.ui.screens.search.SearchViewModel
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.*
import com.eliteprime.app.util.DeviceRenderProfile
import kotlinx.coroutines.delay

private const val TV_SEARCH_PREFS = "ghost_search_prefs"
private const val TV_KEY_RECENT = "recent_queries_v1"

private fun loadTvRecentQueries(context: Context): List<String> {
    val raw = context.getSharedPreferences(TV_SEARCH_PREFS, Context.MODE_PRIVATE)
        .getString(TV_KEY_RECENT, "")
        .orEmpty()
    if (raw.isBlank()) return emptyList()
    return raw.split("||").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
}

private fun saveTvRecentQuery(context: Context, term: String): List<String> {
    val cleaned = term.trim()
    if (cleaned.length < 2) return loadTvRecentQueries(context)
    val updated = (listOf(cleaned) + loadTvRecentQueries(context).filterNot { it.equals(cleaned, ignoreCase = true) }).take(8)
    context.getSharedPreferences(TV_SEARCH_PREFS, Context.MODE_PRIVATE)
        .edit()
        .putString(TV_KEY_RECENT, updated.joinToString("||"))
        .apply()
    return updated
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

/**
 * TV Command-Style Instant Discovery Screen.
 * - Left Command Dock (32%): Compact D-Pad on-screen keyboard (AR/EN/123) + instant command input
 * - Right Command Stage (68%): Unified segmented type bar (All | Movies | Series | Live TV),
 *   1-click recent & trending query pills, and unobstructed 4-column live grouped results.
 */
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

    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val query by viewModel.query.collectAsState()
    val selectedFilter = uiState.activeFilter
    val gridState = rememberLazyGridState()

    var recentQueries by remember { mutableStateOf(loadTvRecentQueries(context)) }
    val recordQuery: () -> Unit = {
        if (query.trim().length >= 2) {
            recentQueries = saveTvRecentQuery(context, query)
        }
    }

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

    // Focus the built-in TV keyboard first so Android system IME does NOT cover the screen
    LaunchedEffect(Unit) {
        delay(180)
        runCatching { firstKeyFocusRequester.requestFocus() }
    }

    LaunchedEffect(selectedFilter, query) {
        runCatching { gridState.scrollToItem(0) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // =========================================================================
            // LEFT COMMAND DOCK (32%): BACK + COMMAND INPUT + ON-SCREEN KEYBOARD
            // =========================================================================
            Surface(
                modifier = Modifier
                    .weight(0.32f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header with Back Pill & Command Title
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
                                    .size(36.dp)
                                    .onFocusChanged { isBackFocused = it.isFocused },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = AppColors.Surface,
                                    focusedContainerColor = AppColors.Brand
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, AppColors.Outline)),
                                    focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
                                )
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.generic_back),
                                        tint = if (isBackFocused) AppColors.Canvas else AppColors.TextPrimary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }

                            Column {
                                Text(
                                    text = stringResource(R.string.tv_search_title),
                                    color = AppColors.TextPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.5.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = stringResource(R.string.tv_search_subtitle),
                                    color = AppColors.TextSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (query.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AppColors.BrandMuted
                            ) {
                                Text(
                                    text = "$totalResultsCount",
                                    color = AppColors.Brand,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    // Command Input Box
                    var isInputFocused by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(AppColors.Surface)
                            .border(
                                width = if (isInputFocused) 1.5.dp else 1.dp,
                                color = if (isInputFocused) AppColors.Brand else AppColors.Outline,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = if (isInputFocused || query.isNotEmpty()) AppColors.Brand else AppColors.TextTertiary,
                            modifier = Modifier.size(17.dp)
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.tv_search_input_placeholder),
                                    color = AppColors.TextTertiary,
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
                                    color = AppColors.TextPrimary
                                ),
                                cursorBrush = SolidColor(AppColors.Brand),
                                keyboardOptions = KeyboardOptions(
                                    hintLocales = LocaleList(Locale("ar"), Locale("en"))
                                ),
                                singleLine = true
                            )
                        }
                    }

                    // Keyboard Controls Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup(),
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
                                if (query.isNotEmpty()) viewModel.onQueryChange(query.dropLast(1))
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

                    // 7-Column On-Screen Character Grid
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusGroup(),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                            onClick = { viewModel.onQueryChange(query + keyLabel) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Subtle Remote Tip Footer
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AppColors.Surface,
                        border = BorderStroke(1.dp, AppColors.Outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Keyboard,
                                contentDescription = null,
                                tint = AppColors.Brand,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.tv_search_keyboard_hint),
                                color = AppColors.TextSecondary,
                                fontSize = 10.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // =========================================================================
            // RIGHT COMMAND DISCOVERY STAGE (68%): SEGMENTED BAR + PILLS + LIVE RESULTS
            // =========================================================================
            Surface(
                modifier = Modifier
                    .weight(0.68f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 1. TOP COMMAND HEADER + SEGMENTED TYPE BAR
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Segmented Type Pill Bar
                        Row(
                            modifier = Modifier.focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GhostTvPillChip(
                                label = if (query.isNotBlank()) "${stringResource(R.string.live_scope_all)} ($totalResultsCount)" else stringResource(R.string.live_scope_all),
                                selected = selectedFilter == SearchResultFilter.ALL,
                                icon = Icons.Default.Apps,
                                onClick = { viewModel.setFilter(SearchResultFilter.ALL) }
                            )
                            GhostTvPillChip(
                                label = if (query.isNotBlank()) "${stringResource(R.string.nav_movies)} (${uiState.movies.size})" else stringResource(R.string.nav_movies),
                                selected = selectedFilter == SearchResultFilter.MOVIES,
                                icon = Icons.Default.Movie,
                                onClick = { viewModel.setFilter(SearchResultFilter.MOVIES) }
                            )
                            GhostTvPillChip(
                                label = if (query.isNotBlank()) "${stringResource(R.string.nav_series)} (${uiState.series.size})" else stringResource(R.string.nav_series),
                                selected = selectedFilter == SearchResultFilter.SERIES,
                                icon = Icons.Default.VideoLibrary,
                                onClick = { viewModel.setFilter(SearchResultFilter.SERIES) }
                            )
                            GhostTvPillChip(
                                label = if (query.isNotBlank()) "${stringResource(R.string.nav_live_short)} (${uiState.channels.size})" else stringResource(R.string.nav_live_short),
                                selected = selectedFilter == SearchResultFilter.LIVE_TV,
                                icon = Icons.Default.LiveTv,
                                onClick = { viewModel.setFilter(SearchResultFilter.LIVE_TV) }
                            )
                        }

                        if (uiState.isLoading && query.trim().length >= 2) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = AppColors.Brand,
                                strokeWidth = 2.dp
                            )
                        }
                    }

                    HorizontalDivider(color = AppColors.Divider)

                    // 2. CONTENT BODY
                    when {
                        query.trim().length < 2 -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                // Recent Searches Pill Strip
                                if (recentQueries.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                        LazyRow(
                                            modifier = Modifier.focusGroup(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(recentQueries, key = { "tv_rec_$it" }) { term ->
                                                GhostTvPillChip(
                                                    label = term,
                                                    selected = false,
                                                    icon = Icons.Default.History,
                                                    onClick = {
                                                        viewModel.onQueryChange(term)
                                                        recentQueries = saveTvRecentQuery(context, term)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                // 2x2 Scope Discovery Cards
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = stringResource(R.string.tv_search_pick_type_title),
                                        color = AppColors.TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        TvCommandScopeCard(
                                            title = stringResource(R.string.tv_search_type_all_title),
                                            subtitle = stringResource(R.string.tv_search_type_all_sub),
                                            icon = Icons.Default.Apps,
                                            isSelected = selectedFilter == SearchResultFilter.ALL,
                                            onClick = { viewModel.setFilter(SearchResultFilter.ALL) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        TvCommandScopeCard(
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
                                        TvCommandScopeCard(
                                            title = stringResource(R.string.tv_search_type_series_title),
                                            subtitle = stringResource(R.string.tv_search_type_series_sub),
                                            icon = Icons.Default.VideoLibrary,
                                            isSelected = selectedFilter == SearchResultFilter.SERIES,
                                            onClick = { viewModel.setFilter(SearchResultFilter.SERIES) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        TvCommandScopeCard(
                                            title = stringResource(R.string.tv_search_type_live_title),
                                            subtitle = stringResource(R.string.tv_search_type_live_sub),
                                            icon = Icons.Default.LiveTv,
                                            isSelected = selectedFilter == SearchResultFilter.LIVE_TV,
                                            onClick = { viewModel.setFilter(SearchResultFilter.LIVE_TV) },
                                            modifier = Modifier.weight(1f)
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
                                        color = AppColors.Brand,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.tv_search_searching),
                                        color = AppColors.TextPrimary,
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
                                            .size(64.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(AppColors.BrandMuted),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SearchOff,
                                            contentDescription = null,
                                            tint = AppColors.Brand,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.tv_search_no_match, query.trim()),
                                        color = AppColors.TextPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp
                                    )
                                    Text(
                                        text = if (totalResultsCount > 0 && selectedFilter != SearchResultFilter.ALL) {
                                            stringResource(R.string.tv_search_other_sections_hint, totalResultsCount)
                                        } else {
                                            stringResource(R.string.tv_search_try_different_hint)
                                        },
                                        color = AppColors.TextSecondary,
                                        fontSize = 13.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        else -> {
                            val showChannels = (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.LIVE_TV) && uiState.channels.isNotEmpty()
                            val showMovies = (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.MOVIES) && uiState.movies.isNotEmpty()
                            val showSeries = (selectedFilter == SearchResultFilter.ALL || selectedFilter == SearchResultFilter.SERIES) && uiState.series.isNotEmpty()

                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(4),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .focusGroup(),
                                contentPadding = PaddingValues(18.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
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
                                            modifier = if (index == 0) Modifier.focusRequester(firstResultFocusRequester) else Modifier,
                                            onClick = {
                                                recordQuery()
                                                onChannelClick(channel)
                                            },
                                            onLongClick = { viewModel.toggleFavorite(channel) }
                                        )
                                    }
                                }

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
                                            modifier = if (!showChannels && index == 0) Modifier.focusRequester(firstResultFocusRequester) else Modifier,
                                            onClick = {
                                                recordQuery()
                                                onMovieClick(movie)
                                            },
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
                                            modifier = if (!showChannels && !showMovies && index == 0) Modifier.focusRequester(firstResultFocusRequester) else Modifier,
                                            onClick = {
                                                recordQuery()
                                                onSeriesClick(series)
                                            },
                                            onLongClick = { viewModel.toggleFavorite(series) }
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

@Composable
private fun TvSearchCharKey(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isReduced = DeviceRenderProfile.isReducedTier()

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .height(31.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isReduced) 1.0f else 1.08f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, AppColors.Outline)),
            focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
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
    val isReduced = DeviceRenderProfile.isReducedTier()

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .height(34.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isReduced) 1.0f else 1.05f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isAccent) AppColors.BrandMuted else AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    1.dp,
                    if (isAccent) AppColors.Brand.copy(alpha = 0.5f) else AppColors.Outline
                )
            ),
            focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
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
                    tint = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = when {
                    isFocused -> AppColors.Canvas
                    isAccent -> AppColors.Brand
                    else -> AppColors.TextPrimary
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
private fun TvCommandScopeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(86.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) AppColors.BrandMuted else AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) AppColors.Brand else AppColors.Outline
                )
            ),
            focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isFocused) AppColors.Canvas.copy(alpha = 0.16f)
                        else if (isSelected) AppColors.Brand
                        else AppColors.CanvasElevated
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isFocused || isSelected) AppColors.Canvas else AppColors.Brand,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = if (isFocused) AppColors.Canvas.copy(alpha = 0.78f) else AppColors.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
            tint = AppColors.Brand,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.5.sp
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = AppColors.BrandMuted
        ) {
            Text(
                text = "$count",
                color = AppColors.Brand,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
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

    val displayTitle = remember(title, rawTitle) { resolveCardDisplayTitle(rawTitle ?: title) }

    TvSurfaceCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, AppColors.Outline)),
            focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Pure unobstructed 2:3 artwork with Ghost TV app logo fallback
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(AppColors.Canvas)
            ) {
                if (!posterUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = imageRequest,
                        contentDescription = displayTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        loading = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) },
                        error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize()) }
                    )
                } else {
                    GhostAppLogoPlaceholder(Modifier.fillMaxSize())
                }
            }

            // Generous fixed-height bottom-docked metadata strip for uniform card height
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(if (isFocused) AppColors.Brand else AppColors.Surface)
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = displayTitle,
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
                    InlineMetaPill(text = badgeText, inverted = isFocused)
                    if (rating != null && rating > 0.0) {
                        InlineMetaPill(
                            text = String.format(java.util.Locale.US, "★ %.1f", rating),
                            inverted = isFocused
                        )
                    }
                    if (qualityTag != null) {
                        InlineMetaPill(text = qualityTag, inverted = isFocused)
                    }
                    if (languageTag != null) {
                        InlineMetaPill(text = languageTag, inverted = isFocused, accent = true)
                    }
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = if (isFocused) AppColors.Canvas else AppColors.Live,
                            modifier = Modifier.size(11.dp)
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

    TvSurfaceCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
            .height(106.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, AppColors.Outline)),
            focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isFocused) AppColors.Canvas.copy(alpha = 0.14f) else AppColors.CanvasElevated),
                    contentAlignment = Alignment.Center
                ) {
                    if (!channel.streamIcon.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = channel.streamIcon,
                            contentDescription = channel.name,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            contentScale = ContentScale.Fit,
                            error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.72f) }
                        )
                    } else {
                        GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.72f)
                    }
                }

                // Instant Play Pill
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isFocused) AppColors.Canvas else AppColors.BrandMuted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = if (isFocused) AppColors.Brand else AppColors.Brand,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = channel.name,
                    color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isFocused) AppColors.Canvas else AppColors.Live)
                    )
                    Text(
                        text = stringResource(R.string.generic_live),
                        color = if (isFocused) AppColors.Canvas.copy(alpha = 0.8f) else AppColors.TextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
