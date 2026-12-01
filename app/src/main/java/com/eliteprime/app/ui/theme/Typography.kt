package com.eliteprime.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Typography as TvTypography
import com.eliteprime.app.R

val CairoFontFamily = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_semibold, FontWeight.Medium),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_extrabold, FontWeight.ExtraBold),
    Font(R.font.cairo_black, FontWeight.Black)
)

private val defaultM3Typography = Typography()

val AppTypography = defaultM3Typography.copy(
    displayLarge = defaultM3Typography.displayLarge.copy(fontFamily = CairoFontFamily),
    displayMedium = defaultM3Typography.displayMedium.copy(fontFamily = CairoFontFamily),
    displaySmall = defaultM3Typography.displaySmall.copy(fontFamily = CairoFontFamily),
    headlineLarge = defaultM3Typography.headlineLarge.copy(fontFamily = CairoFontFamily),
    headlineMedium = defaultM3Typography.headlineMedium.copy(fontFamily = CairoFontFamily),
    headlineSmall = defaultM3Typography.headlineSmall.copy(fontFamily = CairoFontFamily),
    titleLarge = defaultM3Typography.titleLarge.copy(fontFamily = CairoFontFamily),
    titleMedium = defaultM3Typography.titleMedium.copy(fontFamily = CairoFontFamily),
    titleSmall = defaultM3Typography.titleSmall.copy(fontFamily = CairoFontFamily),
    bodyLarge = defaultM3Typography.bodyLarge.copy(fontFamily = CairoFontFamily),
    bodyMedium = defaultM3Typography.bodyMedium.copy(fontFamily = CairoFontFamily),
    bodySmall = defaultM3Typography.bodySmall.copy(fontFamily = CairoFontFamily),
    labelLarge = defaultM3Typography.labelLarge.copy(fontFamily = CairoFontFamily),
    labelMedium = defaultM3Typography.labelMedium.copy(fontFamily = CairoFontFamily),
    labelSmall = defaultM3Typography.labelSmall.copy(fontFamily = CairoFontFamily)
)

private val defaultTvTypography = TvTypography()

val TvAppTypography = defaultTvTypography.copy(
    displayLarge = defaultTvTypography.displayLarge.copy(fontFamily = CairoFontFamily),
    displayMedium = defaultTvTypography.displayMedium.copy(fontFamily = CairoFontFamily),
    displaySmall = defaultTvTypography.displaySmall.copy(fontFamily = CairoFontFamily),
    headlineLarge = defaultTvTypography.headlineLarge.copy(fontFamily = CairoFontFamily),
    headlineMedium = defaultTvTypography.headlineMedium.copy(fontFamily = CairoFontFamily),
    headlineSmall = defaultTvTypography.headlineSmall.copy(fontFamily = CairoFontFamily),
    titleLarge = defaultTvTypography.titleLarge.copy(fontFamily = CairoFontFamily),
    titleMedium = defaultTvTypography.titleMedium.copy(fontFamily = CairoFontFamily),
    titleSmall = defaultTvTypography.titleSmall.copy(fontFamily = CairoFontFamily),
    bodyLarge = defaultTvTypography.bodyLarge.copy(fontFamily = CairoFontFamily),
    bodyMedium = defaultTvTypography.bodyMedium.copy(fontFamily = CairoFontFamily),
    bodySmall = defaultTvTypography.bodySmall.copy(fontFamily = CairoFontFamily),
    labelLarge = defaultTvTypography.labelLarge.copy(fontFamily = CairoFontFamily),
    labelMedium = defaultTvTypography.labelMedium.copy(fontFamily = CairoFontFamily),
    labelSmall = defaultTvTypography.labelSmall.copy(fontFamily = CairoFontFamily)
)
