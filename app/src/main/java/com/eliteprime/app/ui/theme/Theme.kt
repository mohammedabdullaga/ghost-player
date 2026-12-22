package com.eliteprime.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.eliteprime.app.domain.model.ControlPlaneConfig

val LocalControlPlaneConfig = compositionLocalOf { ControlPlaneConfig.DEFAULT }

private val DarkColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    secondary = Secondary,
    background = Background,
    onBackground = OnBackground,
    surface = Surface,
    onSurface = OnSurface,
    error = ErrorColor
)

@Composable
fun MeemTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    controlPlaneConfig: ControlPlaneConfig = LocalControlPlaneConfig.current,
    content: @Composable () -> Unit
) {
    // We always use dark theme for IPTV apps, applying optional control-plane accent/surface overrides
    val colorScheme = remember(controlPlaneConfig.primaryAccentHex, controlPlaneConfig.surfaceColorHex) {
        val dynamicPrimary = controlPlaneConfig.primaryAccentColorArgb()?.let { Color(it) } ?: Primary
        val dynamicSurface = controlPlaneConfig.surfaceColorArgb()?.let { Color(it) } ?: Surface
        DarkColorScheme.copy(
            primary = dynamicPrimary,
            surface = dynamicSurface
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = CairoFontFamily)
        ) {
            content()
        }
    }
}
