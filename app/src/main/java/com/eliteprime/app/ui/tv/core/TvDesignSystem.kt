package com.eliteprime.app.ui.tv.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ColorScheme
import androidx.tv.material3.LocalTextStyle as TvLocalTextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.theme.CairoFontFamily
import com.eliteprime.app.ui.theme.TvAppTypography

object TvColors {
    val Primary: Color get() = AppColors.BrandStrong
    val Background: Color get() = AppColors.Canvas
    val Surface: Color get() = AppColors.Surface

    // Glassmorphism Palette
    val GlassBase: Color get() = AppColors.Canvas.copy(alpha = 0.72f)
    val GlassBorder: Color get() = AppColors.Outline
    val GlassSelection: Color get() = AppColors.Brand.copy(alpha = 0.22f)

    val TextPrimary: Color get() = AppColors.TextPrimary
    val TextSecondary: Color get() = AppColors.TextSecondary
    val TextTertiary: Color get() = AppColors.TextTertiary

    val StarGold: Color get() = AppColors.Gold
}

val TvColorScheme: ColorScheme
    get() = darkColorScheme(
        primary = TvColors.Primary,
        background = TvColors.Background,
        surface = TvColors.Surface,
        onPrimary = AppColors.Canvas,
        onBackground = TvColors.TextPrimary,
        onSurface = TvColors.TextPrimary
    )

@Composable
fun MeemTvTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TvColorScheme,
        typography = TvAppTypography
    ) {
        CompositionLocalProvider(
            TvLocalTextStyle provides TvLocalTextStyle.current.copy(fontFamily = CairoFontFamily),
            androidx.compose.material3.LocalTextStyle provides androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = CairoFontFamily)
        ) {
            content()
        }
    }
}
