package com.eliteprime.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import com.eliteprime.app.util.HeroLanguagePrioritizer
import com.eliteprime.app.util.HeroLanguageTier
import com.eliteprime.app.util.SearchTextNormalizer
import kotlinx.coroutines.delay
import java.text.NumberFormat

private enum class CategoryQuickFilter {
    ALL,
    ARABIC,
    ENGLISH,
    UHD_4K,
    KIDS_ANIME
}

private val CAT_ARABIC_REGEX = Regex(
    """عربي|عربية|عربى|مصري|مصرية|خليجي|خليجية|سوري|سورية|لبناني|لبنانية|شامي|رمضان|شاهد|عراقي|سعودي|كويتي|مغربي|\b(?:ar|ara|arabic|egypt|egyptian|shahid|ramadan|rotana|mbc|osn)\b""",
    RegexOption.IGNORE_CASE
)

private val CAT_ENGLISH_REGEX = Regex(
    """أجنبي|أجنبية|اجنبي|اجنبية|مترجم|مترجمة|\b(?:en|eng|english|hollywood|netflix|disney|apple|hbo|amazon|prime|marvel|dc|us|usa|uk|action|comedy|drama|horror|thriller|sci-?fi|documentary|crime|western|oscar|box\s*office)\b""",
    RegexOption.IGNORE_CASE
)

private val CAT_4K_REGEX = Regex(
    """\b(?:4k|uhd|hdr|dolby|hevc|2160p)\b""",
    RegexOption.IGNORE_CASE
)

private val CAT_KIDS_ANIME_REGEX = Regex(
    """أطفال|اطفال|أنمي|انمي|كارتون|كرتون|ديزني|\b(?:kids?|anime|animation|cartoon|family|disney|pixar)\b""",
    RegexOption.IGNORE_CASE
)

private fun matchesCategoryQuickFilter(categoryName: String, filter: CategoryQuickFilter): Boolean {
    return when (filter) {
        CategoryQuickFilter.ALL -> true
        CategoryQuickFilter.ARABIC -> {
            HeroLanguagePrioritizer.classifyCategoryName(categoryName) != HeroLanguageTier.OTHER_LANGUAGE &&
                CAT_ARABIC_REGEX.containsMatchIn(categoryName)
        }
        CategoryQuickFilter.ENGLISH -> {
            HeroLanguagePrioritizer.classifyCategoryName(categoryName) != HeroLanguageTier.OTHER_LANGUAGE &&
                CAT_ENGLISH_REGEX.containsMatchIn(categoryName)
        }
        CategoryQuickFilter.UHD_4K -> CAT_4K_REGEX.containsMatchIn(categoryName)
        CategoryQuickFilter.KIDS_ANIME -> CAT_KIDS_ANIME_REGEX.containsMatchIn(categoryName)
    }
}

@Composable
private fun CategoryQuickFilter.label(): String = when (this) {
    CategoryQuickFilter.ALL -> stringResource(R.string.category_browser_filter_all)
    CategoryQuickFilter.ARABIC -> stringResource(R.string.category_browser_filter_arabic)
    CategoryQuickFilter.ENGLISH -> stringResource(R.string.category_browser_filter_english)
    CategoryQuickFilter.UHD_4K -> stringResource(R.string.category_browser_filter_4k)
    CategoryQuickFilter.KIDS_ANIME -> stringResource(R.string.category_browser_filter_kids)
}

/**
 * Prominent catalog browser entry card replacing subtle flat strips.
 * Designed as an unmistakable primary browsing CTA on both TV and Mobile.
 */
@Composable
fun GhostCategoryBrowserTriggerBar(
    title: String,
    categoriesCount: Int,
    onOpenBrowser: () -> Unit,
    isTv: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accentGradient = remember {
        Brush.horizontalGradient(
            colors = listOf(
                AppColors.Brand.copy(alpha = 0.16f),
                AppColors.CanvasElevated,
                AppColors.Surface
            )
        )
    }

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurfaceCard(
            onClick = onOpenBrowser,
            modifier = modifier
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = AppColors.CanvasElevated,
                focusedContainerColor = AppColors.Brand
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.2.dp, AppColors.Brand.copy(alpha = 0.36f))),
                focusedBorder = Border(BorderStroke(2.2.dp, AppColors.Focus))
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.015f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isFocused) Modifier.background(accentGradient) else Modifier)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(34.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isFocused) AppColors.Canvas else AppColors.Brand)
                        )
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isFocused) AppColors.Canvas.copy(alpha = 0.18f)
                                    else AppColors.Brand.copy(alpha = 0.18f)
                                )
                                .border(
                                    1.dp,
                                    if (isFocused) AppColors.Canvas.copy(alpha = 0.25f)
                                    else AppColors.Brand.copy(alpha = 0.35f),
                                    RoundedCornerShape(12.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = null,
                                tint = if (isFocused) AppColors.Canvas else AppColors.Brand,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = title,
                                color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.category_browser_subtitle, categoriesCount),
                                color = if (isFocused) AppColors.Canvas.copy(alpha = 0.82f) else AppColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = if (isFocused) AppColors.Canvas else AppColors.Brand
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.category_browser_cta),
                                color = if (isFocused) AppColors.Brand else AppColors.Canvas,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = if (isFocused) AppColors.Brand else AppColors.Canvas,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    } else {
        Surface(
            onClick = onOpenBrowser,
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = AppColors.CanvasElevated,
            border = BorderStroke(1.2.dp, AppColors.Brand.copy(alpha = 0.38f)),
            shadowElevation = 4.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentGradient)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(32.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(AppColors.Brand)
                        )
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(AppColors.Brand.copy(alpha = 0.18f))
                                .border(1.dp, AppColors.Brand.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.GridView,
                                contentDescription = null,
                                tint = AppColors.Brand,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = title,
                                color = AppColors.TextPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.category_browser_subtitle, categoriesCount),
                                color = AppColors.TextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Brand
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_show_all),
                                color = AppColors.Canvas,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = AppColors.Canvas,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Mobile Material 3 ModalBottomSheet category browser with quick filter chips,
 * Arabic/English-normalized instant search, and high-clarity 2-column category cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GhostMobileCategoryBottomSheet(
    title: String,
    categories: List<Category>,
    countProvider: (String) -> Int,
    onDismiss: () -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filterQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(CategoryQuickFilter.ALL) }
    val numberFmt = remember { NumberFormat.getIntegerInstance() }

    val availableFilters = remember(categories) {
        CategoryQuickFilter.entries.mapNotNull { filter ->
            val count = if (filter == CategoryQuickFilter.ALL) {
                categories.size
            } else {
                categories.count { matchesCategoryQuickFilter(it.categoryName, filter) }
            }
            if (filter == CategoryQuickFilter.ALL || count > 0) filter to count else null
        }
    }

    val filtered = remember(categories, filterQuery, activeFilter) {
        val q = filterQuery.trim()
        val prepared = if (q.isNotEmpty()) SearchTextNormalizer.prepareQuery(q) else null
        categories.filter { cat ->
            matchesCategoryQuickFilter(cat.categoryName, activeFilter) &&
                (prepared == null ||
                    cat.categoryName.contains(q, ignoreCase = true) ||
                    SearchTextNormalizer.matchesQuery(cat.categoryName, prepared))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.CanvasElevated,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .width(42.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(AppColors.Outline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(AppColors.Brand.copy(alpha = 0.16f))
                            .border(1.dp, AppColors.Brand.copy(alpha = 0.35f), RoundedCornerShape(11.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = null,
                            tint = AppColors.Brand,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = title,
                            color = AppColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.home_categories_available, filtered.size),
                            color = AppColors.TextSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = AppColors.Surface,
                    border = BorderStroke(1.dp, AppColors.Outline),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Inline category search field
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AppColors.Surface)
                    .border(
                        1.dp,
                        if (filterQuery.isNotEmpty()) AppColors.Brand.copy(alpha = 0.55f) else AppColors.Outline,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (filterQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.category_browser_search_hint),
                            color = AppColors.TextTertiary,
                            fontSize = 13.sp
                        )
                    }
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(AppColors.Brand),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (filterQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = AppColors.TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { filterQuery = "" }
                    )
                }
            }

            // Quick Filter Chips
            if (availableFilters.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(availableFilters, key = { it.first.name }) { (filter, count) ->
                        val isSelected = activeFilter == filter
                        Surface(
                            onClick = { activeFilter = filter },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) AppColors.Brand else AppColors.Surface,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) AppColors.Brand else AppColors.Outline
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = filter.label(),
                                    color = if (isSelected) AppColors.Canvas else AppColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$count",
                                    color = if (isSelected) AppColors.Canvas.copy(alpha = 0.78f) else AppColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = AppColors.TextTertiary,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = stringResource(R.string.category_browser_empty),
                        color = AppColors.TextSecondary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        onClick = {
                            filterQuery = ""
                            activeFilter = CategoryQuickFilter.ALL
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Brand
                    ) {
                        Text(
                            text = stringResource(R.string.vod_brand_clear_filters),
                            color = AppColors.Canvas,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            } else {
                // High-clarity 2-Column Category Grid (2-line titles + crisp item count pills)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    itemsIndexed(filtered, key = { _, cat -> cat.id }) { _, category ->
                        val count = remember(category.categoryId) { countProvider(category.categoryId) }
                        Surface(
                            onClick = {
                                onDismiss()
                                onCategoryClick(category.categoryId, category.categoryName)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = AppColors.Surface,
                            border = BorderStroke(1.dp, AppColors.Outline)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 76.dp)
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(AppColors.Brand.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = AppColors.Brand,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    if (count > 0) {
                                        InlineMetaPill(
                                            text = numberFmt.format(count),
                                            accent = true
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = category.categoryName,
                                    color = AppColors.TextPrimary,
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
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

/**
 * TV 3-Column Floating Glass Category Browser with quick-filter chips, inline search,
 * roomy 2-line category cards, clear item counts, and crisp D-Pad focus highlights.
 */
@Composable
fun GhostTvCategoryBrowserDialog(
    title: String,
    categories: List<Category>,
    countProvider: (String) -> Int,
    onDismiss: () -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit
) {
    val initialRequester = remember { FocusRequester() }
    var filterQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(CategoryQuickFilter.ALL) }
    val numberFmt = remember { NumberFormat.getIntegerInstance() }

    val availableFilters = remember(categories) {
        CategoryQuickFilter.entries.mapNotNull { filter ->
            val count = if (filter == CategoryQuickFilter.ALL) {
                categories.size
            } else {
                categories.count { matchesCategoryQuickFilter(it.categoryName, filter) }
            }
            if (filter == CategoryQuickFilter.ALL || count > 0) filter to count else null
        }
    }

    val filtered = remember(categories, filterQuery, activeFilter) {
        val q = filterQuery.trim()
        val prepared = if (q.isNotEmpty()) SearchTextNormalizer.prepareQuery(q) else null
        categories.filter { cat ->
            matchesCategoryQuickFilter(cat.categoryName, activeFilter) &&
                (prepared == null ||
                    cat.categoryName.contains(q, ignoreCase = true) ||
                    SearchTextNormalizer.matchesQuery(cat.categoryName, prepared))
        }
    }

    LaunchedEffect(Unit) {
        delay(160)
        runCatching { initialRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 920.dp)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(26.dp),
            color = AppColors.CanvasElevated,
            border = BorderStroke(1.2.dp, AppColors.Brand.copy(alpha = 0.30f)),
            shadowElevation = 28.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: Icon + Title + Inline Search + Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(AppColors.Brand.copy(alpha = 0.16f))
                            .border(1.dp, AppColors.Brand.copy(alpha = 0.38f), RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = null,
                            tint = AppColors.Brand,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = AppColors.TextPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.home_categories_available, filtered.size),
                            color = AppColors.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Compact TV search input
                    var searchFocused by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .width(250.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(AppColors.Surface)
                            .border(
                                width = if (searchFocused) 2.dp else 1.dp,
                                color = if (searchFocused) AppColors.Brand else AppColors.Outline,
                                shape = RoundedCornerShape(13.dp)
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = if (searchFocused) AppColors.Brand else AppColors.TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (filterQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.category_browser_search_hint),
                                    color = AppColors.TextTertiary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = AppColors.TextPrimary, fontSize = 13.sp),
                                cursorBrush = SolidColor(AppColors.Brand),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { searchFocused = it.isFocused }
                            )
                        }
                        if (filterQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear",
                                tint = AppColors.TextSecondary,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { filterQuery = "" }
                            )
                        }
                    }

                    var closeFocused by remember { mutableStateOf(false) }
                    TvSurfaceCard(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .onFocusChanged { closeFocused = it.isFocused },
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(13.dp)),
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
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = if (closeFocused) AppColors.Canvas else AppColors.TextPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Quick Filter Chips Row (D-pad focusable)
                if (availableFilters.size > 1) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(availableFilters, key = { it.first.name }) { (filter, count) ->
                            val isSelected = activeFilter == filter
                            var chipFocused by remember { mutableStateOf(false) }
                            TvSurfaceCard(
                                onClick = { activeFilter = filter },
                                modifier = Modifier.onFocusChanged { chipFocused = it.isFocused },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(20.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = if (isSelected) AppColors.Brand.copy(alpha = 0.22f) else AppColors.Surface,
                                    focusedContainerColor = AppColors.Brand
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(
                                        BorderStroke(
                                            1.dp,
                                            if (isSelected) AppColors.Brand.copy(alpha = 0.7f) else AppColors.Outline
                                        )
                                    ),
                                    focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
                                ),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = filter.label(),
                                        color = when {
                                            chipFocused -> AppColors.Canvas
                                            isSelected -> AppColors.Brand
                                            else -> AppColors.TextPrimary
                                        },
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "$count",
                                        color = when {
                                            chipFocused -> AppColors.Canvas.copy(alpha = 0.8f)
                                            isSelected -> AppColors.Brand.copy(alpha = 0.85f)
                                            else -> AppColors.TextSecondary
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = AppColors.Divider)

                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = AppColors.TextTertiary,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = stringResource(R.string.category_browser_empty),
                            color = AppColors.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        var resetFocused by remember { mutableStateOf(false) }
                        TvSurfaceCard(
                            onClick = {
                                filterQuery = ""
                                activeFilter = CategoryQuickFilter.ALL
                            },
                            modifier = Modifier.onFocusChanged { resetFocused = it.isFocused },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = AppColors.Brand.copy(alpha = 0.22f),
                                focusedContainerColor = AppColors.Brand
                            ),
                            border = ClickableSurfaceDefaults.border(
                                border = Border(BorderStroke(1.dp, AppColors.Brand)),
                                focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.vod_brand_clear_filters),
                                color = if (resetFocused) AppColors.Canvas else AppColors.Brand,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                            )
                        }
                    }
                } else {
                    val chunked = remember(filtered) { filtered.chunked(3) }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(11.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(chunked.size) { rowIndex ->
                            val triple = chunked[rowIndex]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(11.dp)
                            ) {
                                triple.forEachIndexed { colIndex, category ->
                                    val count = remember(category.categoryId) { countProvider(category.categoryId) }
                                    val formattedCount = remember(count) {
                                        if (count > 0) numberFmt.format(count) else null
                                    }
                                    val mod = if (rowIndex == 0 && colIndex == 0) {
                                        Modifier
                                            .weight(1f)
                                            .focusRequester(initialRequester)
                                    } else {
                                        Modifier.weight(1f)
                                    }
                                    GhostTvCategoryTile(
                                        name = category.categoryName,
                                        formattedCount = formattedCount,
                                        modifier = mod,
                                        onClick = {
                                            onDismiss()
                                            onCategoryClick(category.categoryId, category.categoryName)
                                        }
                                    )
                                }
                                repeat(3 - triple.size) {
                                    Spacer(modifier = Modifier.weight(1f))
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
private fun GhostTvCategoryTile(
    name: String,
    formattedCount: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .height(82.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, AppColors.Outline)),
            focusedBorder = Border(BorderStroke(2.2.dp, AppColors.Focus))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.025f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isFocused) AppColors.Canvas.copy(alpha = 0.16f)
                        else AppColors.Brand.copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = if (isFocused) AppColors.Canvas else AppColors.Brand,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = name,
                    color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (formattedCount != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.category_browser_items_count, formattedCount),
                        color = if (isFocused) AppColors.Canvas.copy(alpha = 0.78f) else AppColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = if (isFocused) AppColors.Canvas else AppColors.TextTertiary.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
