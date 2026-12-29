package com.eliteprime.app.ui.screens.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.personalization.TasteScoringEngine
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasteOnboardingScreen(
    onFinished: () -> Unit,
    viewModel: TasteOnboardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val isTv = LocalContext.current.isTelevisionDevice()
    val isArabic = LocalLayoutDirection.current == LayoutDirection.Rtl

    val firstGenreFocusRequester = remember { FocusRequester() }
    val firstSeedFocusRequester = remember { FocusRequester() }
    val primaryCtaFocusRequester = remember { FocusRequester() }

    var isSkipFocused by remember { mutableStateOf(false) }
    var isBackFocused by remember { mutableStateOf(false) }
    var isPrimaryCtaFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isTv, uiState.step, uiState.filteredTitles.isEmpty()) {
        if (isTv) {
            delay(80)
            runCatching {
                when {
                    uiState.step == 0 -> firstGenreFocusRequester.requestFocus()
                    uiState.filteredTitles.isNotEmpty() -> firstSeedFocusRequester.requestFocus()
                    else -> primaryCtaFocusRequester.requestFocus()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.background, palette.surface.copy(alpha = 0.96f), palette.background)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isTv) 44.dp else 20.dp, vertical = if (isTv) 24.dp else 16.dp)
        ) {
            // Top bar: Step indicator + Skip button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(palette.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (uiState.step == 0) {
                                stringResource(R.string.onboarding_step1_eyebrow)
                            } else {
                                stringResource(R.string.onboarding_step2_eyebrow)
                            },
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (uiState.step == 0) {
                                stringResource(R.string.onboarding_step1_title)
                            } else {
                                stringResource(R.string.onboarding_step2_title)
                            },
                            color = palette.textPrimary,
                            fontSize = if (isTv) 26.sp else 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                TextButton(
                    onClick = { viewModel.skipOnboarding(onFinished) },
                    enabled = !uiState.isSubmitting,
                    shape = shapes.buttonShape,
                    border = if (isSkipFocused) BorderStroke(1.8.dp, palette.textPrimary) else null,
                    modifier = Modifier.onFocusChanged { isSkipFocused = it.isFocused }
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_skip),
                        color = if (isSkipFocused) palette.textPrimary else palette.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = if (isSkipFocused) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val activeAppName = com.eliteprime.app.ui.theme.LocalBrandConfig.current.resolvedAppName()
            Text(
                text = if (uiState.step == 0) {
                    stringResource(R.string.onboarding_step1_desc, activeAppName)
                } else {
                    stringResource(
                        R.string.onboarding_step2_desc,
                        uiState.selectedSeeds.size,
                        TasteOnboardingViewModel.MAX_SEED_TITLES
                    )
                },
                color = palette.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Main content area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (uiState.step == 0) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        item(key = "genres_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.onboarding_favorite_genres),
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    TasteScoringEngine.GENRE_OPTIONS.forEachIndexed { index, option ->
                                        val selected = option.key in uiState.selectedGenres
                                        TasteSelectChip(
                                            label = if (isArabic) option.labelAr else option.labelEn,
                                            selected = selected,
                                            modifier = if (index == 0) {
                                                Modifier.focusRequester(firstGenreFocusRequester)
                                            } else {
                                                Modifier
                                            },
                                            onClick = { viewModel.toggleGenre(option.key) }
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "brands_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = stringResource(R.string.onboarding_favorite_brands),
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    TasteScoringEngine.BRAND_OPTIONS.forEach { option ->
                                        val selected = option.key in uiState.selectedBrands
                                        TasteSelectChip(
                                            label = if (isArabic) option.labelAr else option.labelEn,
                                            selected = selected,
                                            accentColor = palette.secondary,
                                            onClick = { viewModel.toggleBrand(option.key) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!isTv) {
                            OutlinedTextField(
                                value = uiState.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                shape = shapes.buttonShape,
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.onboarding_filter_placeholder),
                                        color = palette.textSecondary,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = palette.textSecondary
                                    )
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = palette.primary,
                                    unfocusedBorderColor = palette.divider,
                                    focusedTextColor = palette.textPrimary,
                                    unfocusedTextColor = palette.textPrimary,
                                    focusedContainerColor = palette.surfaceElevated.copy(alpha = 0.6f),
                                    unfocusedContainerColor = palette.surfaceElevated.copy(alpha = 0.45f)
                                )
                            )
                        }

                        val columns = if (isTv) GridCells.Fixed(5) else GridCells.Adaptive(minSize = 108.dp)
                        LazyVerticalGrid(
                            columns = columns,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            itemsIndexed(
                                items = uiState.filteredTitles,
                                key = { _, item -> "${item.mediaType}_${item.title}" }
                            ) { index, seed ->
                                val isSelected = uiState.selectedSeeds.any {
                                    it.title.equals(seed.title, ignoreCase = true)
                                }
                                SeedTitleCard(
                                    seed = seed,
                                    selected = isSelected,
                                    modifier = if (index == 0) {
                                        Modifier.focusRequester(firstSeedFocusRequester)
                                    } else {
                                        Modifier
                                    },
                                    onClick = { viewModel.toggleSeed(seed) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Footer CTA bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (uiState.step == 1) {
                    OutlinedButton(
                        onClick = { viewModel.goToStep(0) },
                        shape = shapes.buttonShape,
                        border = BorderStroke(
                            width = if (isBackFocused) 2.dp else 1.dp,
                            color = if (isBackFocused) palette.textPrimary else palette.divider
                        ),
                        enabled = !uiState.isSubmitting,
                        modifier = Modifier.onFocusChanged { isBackFocused = it.isFocused }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = palette.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.generic_back), color = palette.textPrimary)
                    }
                } else {
                    Text(
                        text = stringResource(
                            R.string.onboarding_selected_counts,
                            uiState.selectedGenres.size,
                            uiState.selectedBrands.size
                        ),
                        color = palette.textSecondary,
                        fontSize = 12.5.sp
                    )
                }

                if (uiState.step == 0) {
                    Button(
                        onClick = { viewModel.goToStep(1) },
                        shape = shapes.buttonShape,
                        border = if (isPrimaryCtaFocused) BorderStroke(2.dp, palette.textPrimary) else null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.background
                        ),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                        modifier = Modifier
                            .focusRequester(primaryCtaFocusRequester)
                            .onFocusChanged { isPrimaryCtaFocused = it.isFocused }
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_next_pick_titles),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = { viewModel.finishOnboarding(onFinished) },
                        shape = shapes.buttonShape,
                        enabled = !uiState.isSubmitting,
                        border = if (isPrimaryCtaFocused) BorderStroke(2.dp, palette.textPrimary) else null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.background
                        ),
                        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                        modifier = Modifier
                            .focusRequester(primaryCtaFocusRequester)
                            .onFocusChanged { isPrimaryCtaFocused = it.isFocused }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.selectedSeeds.isEmpty()) {
                                stringResource(R.string.onboarding_save_preferences)
                            } else {
                                stringResource(
                                    R.string.onboarding_personalize_home_count,
                                    uiState.selectedSeeds.size
                                )
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TasteSelectChip(
    label: String,
    selected: Boolean,
    accentColor: Color = LocalBrandPalette.current.primary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clip(shapes.buttonShape)
            .clickable(onClick = onClick),
        shape = shapes.buttonShape,
        color = when {
            selected -> accentColor.copy(alpha = 0.22f)
            isFocused -> palette.surfaceElevated
            else -> palette.surface
        },
        border = BorderStroke(
            width = if (isFocused || selected) 1.5.dp else 1.dp,
            color = when {
                isFocused -> palette.textPrimary
                selected -> accentColor
                else -> palette.divider
            }
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                color = if (selected) palette.textPrimary else palette.textSecondary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun SeedTitleCard(
    seed: TasteScoringEngine.OnboardingSeedTitle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    var isFocused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clip(shapes.cardShape)
            .background(if (selected) palette.primary.copy(alpha = 0.16f) else palette.surface)
            .border(
                width = if (selected || isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused -> palette.textPrimary
                    selected -> palette.primary
                    else -> palette.divider
                },
                shape = shapes.cardShape
            )
            .clickable(onClick = onClick)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            if (seed.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = seed.posterUrl,
                    contentDescription = seed.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = seed.title.take(2).uppercase(),
                    color = palette.primary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(palette.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = palette.background,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (seed.mediaType == "tv") {
                        stringResource(R.string.badge_series)
                    } else {
                        stringResource(R.string.badge_movie)
                    },
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = seed.title,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp
        )
    }
}
