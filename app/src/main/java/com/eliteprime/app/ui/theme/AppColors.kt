package com.eliteprime.app.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Snapshot-state-backed global theme color tokens.
 *
 * Defaults to the exact original MeeM Classic Obsidian & Cinema Teal palette (`#0B0E14` / `#00D2C4`),
 * and automatically recomposes EVERY screen, rail, hero stage, card, dialog, and overlay across
 * Mobile & Android TV whenever the user or Cloudflare switches between the 3 themes:
 * - MeeM Classic (`meem_classic`)
 * - Midnight Cinema (`midnight_navy`)
 * - Velvet Rose & Champagne (`velvet_rose`)
 */
object AppColors {
    private var activePalette by mutableStateOf(MeemClassicPalette)
    private var activeStyle by mutableStateOf(MeemClassicStyle)

    fun applyTheme(palette: BrandPalette, style: BrandThemeStyle) {
        if (activePalette != palette) {
            activePalette = palette
        }
        if (activeStyle != style) {
            activeStyle = style
        }
    }

    val currentStyle: BrandThemeStyle
        get() = activeStyle

    val currentPresetKey: String
        get() = activePalette.presetKey

    val isExactClassicDefault: Boolean
        get() = activePalette == MeemClassicPalette

    // Deep Canvas & Surface hierarchy
    val Canvas: Color
        get() = if (isExactClassicDefault) Color(0xFF0B0E14) else activePalette.background

    val CanvasElevated: Color
        get() = if (isExactClassicDefault) Color(0xFF121620) else lerp(activePalette.background, activePalette.surface, 0.52f)

    val Surface: Color
        get() = if (isExactClassicDefault) Color(0xFF1A202C) else activePalette.surface

    val SurfaceElevated: Color
        get() = if (isExactClassicDefault) Color(0xFF232B3A) else activePalette.surfaceElevated

    val SurfaceEmphasis: Color
        get() = if (isExactClassicDefault) Color(0xFF2D3748) else lerp(activePalette.surfaceElevated, activePalette.primary, 0.10f)

    val SurfaceAccent: Color
        get() = if (isExactClassicDefault) Color(0xFF00B8D4) else activePalette.secondary

    // Brand Colors
    val Brand: Color
        get() = if (isExactClassicDefault) Color(0xFF00D2C4) else activePalette.primary

    val BrandMuted: Color
        get() = if (isExactClassicDefault) Color(0x2600D2C4) else activePalette.primary.copy(alpha = 0.20f)

    val BrandStrong: Color
        get() = if (isExactClassicDefault) Color(0xFF00E5FF) else activePalette.secondary

    val Focus: Color
        get() = if (isExactClassicDefault) Color(0xFFFFFFFF) else activePalette.textPrimary

    val TextPrimary: Color
        get() = if (isExactClassicDefault) Color(0xFFFFFFFF) else activePalette.textPrimary

    val TextSecondary: Color
        get() = if (isExactClassicDefault) Color(0xFFCBD5E1) else activePalette.textSecondary

    val TextTertiary: Color
        get() = if (isExactClassicDefault) Color(0xFF8A96AA) else activePalette.textSecondary.copy(alpha = 0.72f)

    val TextDisabled: Color
        get() = if (isExactClassicDefault) Color(0xFF556075) else activePalette.textSecondary.copy(alpha = 0.42f)

    val Live: Color = Color(0xFFFF5C61)
    val Success: Color = Color(0xFF4FD39A)
    val Warning: Color = Color(0xFFFFC766)
    val Info: Color
        get() = if (isExactClassicDefault) Color(0xFF57C9FF) else activePalette.primary

    val Divider: Color
        get() = when {
            isExactClassicDefault -> Color(0x14FFFFFF)
            activePalette.isVelvetRose -> activePalette.divider.copy(alpha = 0.85f)
            else -> activePalette.divider.copy(alpha = 0.65f)
        }

    val Outline: Color
        get() = when {
            isExactClassicDefault -> Color(0x1FFFFFFF)
            activePalette.isVelvetRose -> lerp(activePalette.divider, activePalette.secondary, 0.28f)
            else -> lerp(activePalette.divider, activePalette.primary, 0.22f)
        }

    val HeroTop: Color
        get() = Canvas.copy(alpha = 0.80f)

    val HeroBottom: Color
        get() = Canvas.copy(alpha = 0.96f)

    // Glass & Playbox colors
    val PlayboxBlue: Color
        get() = Brand

    val PlayboxBlueDark: Color
        get() = if (isExactClassicDefault) Color(0xFF0E7490) else lerp(activePalette.primary, activePalette.background, 0.55f)

    val PlayboxGlass: Color
        get() = CanvasElevated.copy(alpha = 0.84f)

    val PlayboxInnerGlass: Color
        get() = Surface.copy(alpha = 0.62f)

    // Live TV Refactor colors
    val LiveBackground: Color
        get() = Canvas

    val LiveFocusPurple: Color
        get() = if (isExactClassicDefault) Color(0xFF1E293B) else SurfaceElevated

    val LiveAccentAmber: Color
        get() = Brand

    val LiveFocusBar: Color
        get() = if (isExactClassicDefault) Color(0xFFFFFFFF) else activePalette.secondary

    val MeemAccent: Color
        get() = Brand

    // Premium/Trending colors
    val Gold: Color
        get() = if (isExactClassicDefault) Color(0xFFFFD700) else activePalette.secondary

    val Silver: Color = Color(0xFFE2E8F0)

    val Diamond: Color
        get() = if (isExactClassicDefault) Color(0xFF38BDF8) else activePalette.primary

    // Light Theme Mobile Colors
    val MobileLightSurface: Color = Color(0xCCFFFFFF)
    val MobileLightTextPrimary: Color = Color(0xFF0B0E14)
    val MobileLightTextSecondary: Color = Color(0xFF475569)
    val MobileLightDivider: Color = Color(0x1A0B0E14)
}
