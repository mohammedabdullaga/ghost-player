package com.eliteprime.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eliteprime.app.domain.model.BrandButtonShape
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.domain.model.BrandThemeConfig
import com.eliteprime.app.domain.model.BrandUiConfig
import com.eliteprime.app.domain.model.ControlPlaneConfig

val LocalControlPlaneConfig = compositionLocalOf { ControlPlaneConfig.DEFAULT }
val LocalBrandConfig = compositionLocalOf { BrandConfig.defaultFor(BrandConfig.DEFAULT_BRAND_ID) }
val LocalBrandPalette = compositionLocalOf { MeemClassicPalette }
val LocalBrandStyle = compositionLocalOf { MeemClassicStyle }
val LocalBrandShapes = compositionLocalOf { resolveBrandShapes(BrandUiConfig(), BrandThemeConfig.PRESET_MEEM_CLASSIC) }

enum class SectionAccentStyle {
    /** Original MeeM Classic clean typography with zero extra bars. */
    NONE,
    /** Midnight Cinema sharp vertical electric-blue/gold broadcast accent bar. */
    VERTICAL_BAR,
    /** Velvet Rose & Champagne warm champagne gold diamond/dot emblem. */
    CHAMPAGNE_DOT
}

@Immutable
data class BrandPaletteSpec(
    val presetKey: String,
    val backgroundArgb: Long,
    val surfaceArgb: Long,
    val surfaceElevatedArgb: Long,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val textPrimaryArgb: Long,
    val textSecondaryArgb: Long,
    val dividerArgb: Long
)

@Immutable
data class BrandPalette(
    val presetKey: String,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val primary: Color,
    val secondary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color
) {
    val onPrimary: Color
        get() = if (primary.luminance() > 0.42f) Color(0xFF060B12) else Color.White
    val onSecondary: Color
        get() = if (secondary.luminance() > 0.42f) Color(0xFF060B12) else Color.White
    val onTextPrimary: Color
        get() = if (textPrimary.luminance() > 0.42f) Color(0xFF060B12) else Color.White
    val isVelvetRose: Boolean
        get() = presetKey == BrandThemeConfig.PRESET_VELVET_ROSE
}

/**
 * Complete visual style geometry & atmospheric profile paired with each of the 3 themes so switching
 * themes transforms BOTH colors AND structural style (corners, hero tilt, borders, glow, section accents).
 */
@Immutable
data class BrandThemeStyle(
    val presetKey: String,
    val displayName: String,
    val styleTagline: String,
    val heroCornerDp: Dp,
    val posterCornerDp: Dp,
    val cardCornerDp: Dp,
    val railCornerDp: Dp,
    val navItemCornerDp: Dp,
    val buttonCornerDp: Dp,
    val chipCornerDp: Dp,
    val borderWidthDp: Dp,
    val focusedBorderWidthDp: Dp,
    val posterTiltDegrees: Float,
    val sectionAccentStyle: SectionAccentStyle,
    val backgroundGradientTop: Color,
    val backgroundGradientMid: Color,
    val backgroundGradientBottom: Color,
    val heroWashAlpha: Float,
    val heroAccentTintAlpha: Float,
    val isFullPillButtons: Boolean = false
) {
    val heroShape: Shape get() = RoundedCornerShape(heroCornerDp)
    val posterShape: Shape get() = RoundedCornerShape(posterCornerDp)
    val cardShape: Shape get() = RoundedCornerShape(cardCornerDp)
    val railShape: Shape get() = RoundedCornerShape(railCornerDp)
    val navItemShape: Shape get() = RoundedCornerShape(navItemCornerDp)
    val buttonShape: Shape get() = if (isFullPillButtons) CircleShape else RoundedCornerShape(buttonCornerDp)
    val chipShape: Shape get() = if (isFullPillButtons) CircleShape else RoundedCornerShape(chipCornerDp)
}

@Immutable
data class BrandShapes(
    val buttonStyle: BrandButtonShape,
    val buttonShape: Shape,
    val chipShape: Shape,
    val cardShape: Shape,
    val cardRadiusDp: Dp
)

// ============================================================================
// 1. MEEM CLASSIC (MAIN DEFAULT THEME — ORIGINAL OBSIDIAN & CINEMA TEAL)
// ============================================================================
val MeemClassicPaletteSpec = BrandPaletteSpec(
    presetKey = BrandThemeConfig.PRESET_MEEM_CLASSIC,
    backgroundArgb = 0xFF0B0E14L,
    surfaceArgb = 0xFF1A202CL,
    surfaceElevatedArgb = 0xFF232B3AL,
    primaryArgb = 0xFF00D2C4L,
    secondaryArgb = 0xFF00E5FFL,
    textPrimaryArgb = 0xFFFFFFFFL,
    textSecondaryArgb = 0xFFCBD5E1L,
    dividerArgb = 0x1FFFFFFFL
)

val MeemClassicStyle = BrandThemeStyle(
    presetKey = BrandThemeConfig.PRESET_MEEM_CLASSIC,
    displayName = "MeeM Classic",
    styleTagline = "Original Obsidian & Teal · Balanced Cinema",
    heroCornerDp = 24.dp,
    posterCornerDp = 18.dp,
    cardCornerDp = 16.dp,
    railCornerDp = 22.dp,
    navItemCornerDp = 14.dp,
    buttonCornerDp = 19.dp,
    chipCornerDp = 16.dp,
    borderWidthDp = 1.dp,
    focusedBorderWidthDp = 2.dp,
    posterTiltDegrees = -4.5f,
    sectionAccentStyle = SectionAccentStyle.NONE,
    backgroundGradientTop = Color(0xFF120A24),
    backgroundGradientMid = Color(0xFF0B0718),
    backgroundGradientBottom = Color(0xFF07050F),
    heroWashAlpha = 0.22f,
    heroAccentTintAlpha = 0.0f,
    isFullPillButtons = false
)

// ============================================================================
// 2. MIDNIGHT CINEMA (ARCHITECTURAL SHARP-MODERN ROYAL NAVY & GOLD)
// ============================================================================
val MidnightNavyPaletteSpec = BrandPaletteSpec(
    presetKey = BrandThemeConfig.PRESET_MIDNIGHT_NAVY,
    backgroundArgb = 0xFF090E1AL,
    surfaceArgb = 0xFF111A2EL,
    surfaceElevatedArgb = 0xFF1A2642L,
    primaryArgb = 0xFF38BDF8L,
    secondaryArgb = 0xFFF59E0BL,
    textPrimaryArgb = 0xFFF8FAFCL,
    textSecondaryArgb = 0xFF94A3B8L,
    dividerArgb = 0xFF1E293BL
)

val MidnightCinemaStyle = BrandThemeStyle(
    presetKey = BrandThemeConfig.PRESET_MIDNIGHT_NAVY,
    displayName = "Midnight Cinema",
    styleTagline = "Royal Navy & Gold · Sharp Architectural",
    heroCornerDp = 10.dp,
    posterCornerDp = 8.dp,
    cardCornerDp = 8.dp,
    railCornerDp = 10.dp,
    navItemCornerDp = 8.dp,
    buttonCornerDp = 8.dp,
    chipCornerDp = 6.dp,
    borderWidthDp = 1.3.dp,
    focusedBorderWidthDp = 2.4.dp,
    posterTiltDegrees = 0f,
    sectionAccentStyle = SectionAccentStyle.VERTICAL_BAR,
    backgroundGradientTop = Color(0xFF132752),
    backgroundGradientMid = Color(0xFF090E1A),
    backgroundGradientBottom = Color(0xFF04070F),
    heroWashAlpha = 0.30f,
    heroAccentTintAlpha = 0.16f,
    isFullPillButtons = false
)

// ============================================================================
// 3. VELVET ROSE & CHAMPAGNE (LUXURY EDITORIAL PLUM & PLUSH CURVES)
// ============================================================================
val VelvetRosePaletteSpec = BrandPaletteSpec(
    presetKey = BrandThemeConfig.PRESET_VELVET_ROSE,
    backgroundArgb = 0xFF140B14L,
    surfaceArgb = 0xFF221322L,
    surfaceElevatedArgb = 0xFF2E1A2EL,
    primaryArgb = 0xFFE879A9L,
    secondaryArgb = 0xFFE6C29FL,
    textPrimaryArgb = 0xFFFDF2F8L,
    textSecondaryArgb = 0xFFC4A7B8L,
    dividerArgb = 0xFF3A2338L
)

val VelvetRoseStyle = BrandThemeStyle(
    presetKey = BrandThemeConfig.PRESET_VELVET_ROSE,
    displayName = "Velvet Rose",
    styleTagline = "Plum Rose & Champagne · Luxury Plush",
    heroCornerDp = 30.dp,
    posterCornerDp = 22.dp,
    cardCornerDp = 22.dp,
    railCornerDp = 28.dp,
    navItemCornerDp = 22.dp,
    buttonCornerDp = 50.dp,
    chipCornerDp = 50.dp,
    borderWidthDp = 1.25.dp,
    focusedBorderWidthDp = 2.5.dp,
    posterTiltDegrees = -6.5f,
    sectionAccentStyle = SectionAccentStyle.CHAMPAGNE_DOT,
    backgroundGradientTop = Color(0xFF351335),
    backgroundGradientMid = Color(0xFF140B14),
    backgroundGradientBottom = Color(0xFF0A050B),
    heroWashAlpha = 0.28f,
    heroAccentTintAlpha = 0.18f,
    isFullPillButtons = true
)

val MeemClassicPalette = MeemClassicPaletteSpec.toComposePalette()
val MidnightNavyPalette = MidnightNavyPaletteSpec.toComposePalette()
val VelvetRosePalette = VelvetRosePaletteSpec.toComposePalette()

fun BrandPaletteSpec.toComposePalette(): BrandPalette = BrandPalette(
    presetKey = presetKey,
    background = Color(backgroundArgb),
    surface = Color(surfaceArgb),
    surfaceElevated = Color(surfaceElevatedArgb),
    primary = Color(primaryArgb),
    secondary = Color(secondaryArgb),
    textPrimary = Color(textPrimaryArgb),
    textSecondary = Color(textSecondaryArgb),
    divider = Color(dividerArgb)
)

private fun blendArgb(baseArgb: Long, tintArgb: Long, ratio: Float): Long {
    val t = ratio.coerceIn(0f, 1f)
    val a1 = ((baseArgb shr 24) and 0xFF).toInt()
    val r1 = ((baseArgb shr 16) and 0xFF).toInt()
    val g1 = ((baseArgb shr 8) and 0xFF).toInt()
    val b1 = (baseArgb and 0xFF).toInt()
    val a2 = ((tintArgb shr 24) and 0xFF).toInt()
    val r2 = ((tintArgb shr 16) and 0xFF).toInt()
    val g2 = ((tintArgb shr 8) and 0xFF).toInt()
    val b2 = (tintArgb and 0xFF).toInt()
    val a = (a1 + (a2 - a1) * t).toInt().coerceIn(0, 255).toLong()
    val r = (r1 + (r2 - r1) * t).toInt().coerceIn(0, 255).toLong()
    val g = (g1 + (g2 - g1) * t).toInt().coerceIn(0, 255).toLong()
    val b = (b1 + (b2 - b1) * t).toInt().coerceIn(0, 255).toLong()
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

fun resolveBrandStyle(
    presetKey: String,
    brandPalette: BrandPalette? = null,
    ui: BrandUiConfig = BrandUiConfig(),
    customDisplayName: String = "",
    appName: String = BrandConfig.DEFAULT_APP_NAME
): BrandThemeStyle = when (presetKey.trim().lowercase()) {
    BrandThemeConfig.PRESET_MIDNIGHT_NAVY -> MidnightCinemaStyle
    BrandThemeConfig.PRESET_VELVET_ROSE -> VelvetRoseStyle
    BrandThemeConfig.PRESET_CUSTOM -> {
        val radiusDp = ui.resolvedCardRadiusDp().dp
        val btnStyle = ui.resolvedButtonShape()
        val isFullPill = btnStyle == BrandButtonShape.PILL
        val btnCorner = when (btnStyle) {
            BrandButtonShape.SHARP -> 6.dp
            BrandButtonShape.ROUNDED -> 12.dp
            BrandButtonShape.PILL -> 50.dp
        }
        val bg = brandPalette?.background ?: MeemClassicPalette.background
        val primary = brandPalette?.primary ?: MeemClassicPalette.primary
        val gradTop = androidx.compose.ui.graphics.lerp(bg, primary, 0.11f)
        val gradBottom = androidx.compose.ui.graphics.lerp(bg, Color.Black, 0.32f)
        val fallbackCustomName = if (!appName.trim().equals(BrandConfig.DEFAULT_APP_NAME, ignoreCase = true) && appName.isNotBlank()) {
            "${appName.trim()} Theme"
        } else {
            "Custom Brand Theme"
        }
        BrandThemeStyle(
            presetKey = BrandThemeConfig.PRESET_CUSTOM,
            displayName = customDisplayName.ifBlank { fallbackCustomName },
            styleTagline = "Custom Brand Palette",
            heroCornerDp = (ui.resolvedCardRadiusDp() + 8).coerceIn(8, 30).dp,
            posterCornerDp = (ui.resolvedCardRadiusDp() + 2).coerceIn(6, 24).dp,
            cardCornerDp = radiusDp.coerceAtLeast(6.dp),
            railCornerDp = (ui.resolvedCardRadiusDp() + 6).coerceIn(8, 28).dp,
            navItemCornerDp = if (isFullPill) 22.dp else btnCorner,
            buttonCornerDp = btnCorner,
            chipCornerDp = btnCorner,
            borderWidthDp = 1.2.dp,
            focusedBorderWidthDp = 2.3.dp,
            posterTiltDegrees = if (btnStyle == BrandButtonShape.SHARP) 0f else -4.0f,
            sectionAccentStyle = when (btnStyle) {
                BrandButtonShape.SHARP -> SectionAccentStyle.VERTICAL_BAR
                BrandButtonShape.PILL -> SectionAccentStyle.CHAMPAGNE_DOT
                BrandButtonShape.ROUNDED -> SectionAccentStyle.NONE
            },
            backgroundGradientTop = gradTop,
            backgroundGradientMid = bg,
            backgroundGradientBottom = gradBottom,
            heroWashAlpha = 0.22f,
            heroAccentTintAlpha = 0.10f,
            isFullPillButtons = isFullPill
        )
    }
    else -> {
        val classicPrefix = if (appName.trim().equals(BrandConfig.DEFAULT_APP_NAME, ignoreCase = true) ||
            appName.trim().startsWith("meem", ignoreCase = true) ||
            appName.isBlank()
        ) {
            "MeeM"
        } else {
            appName.trim()
        }
        if (brandPalette != null && brandPalette != MeemClassicPalette) {
            MeemClassicStyle.copy(
                displayName = "$classicPrefix Classic",
                backgroundGradientTop = androidx.compose.ui.graphics.lerp(brandPalette.background, brandPalette.primary, 0.22f),
                backgroundGradientMid = brandPalette.background,
                backgroundGradientBottom = androidx.compose.ui.graphics.lerp(brandPalette.background, Color.Black, 0.35f),
                heroAccentTintAlpha = 0.14f
            )
        } else {
            MeemClassicStyle.copy(displayName = "$classicPrefix Classic")
        }
    }
}

/**
 * Pure theme resolver used by both Compose runtime and JVM unit tests.
 *
 * Resolution rules:
 * 1. If [BrandUiConfig.allowUserThemeSwitch] is true and [userThemePreset] is set to a valid preset
 *    (`meem_classic`, `midnight_navy`, `velvet_rose`, or `custom`), honor the user's selected preset.
 * 2. Otherwise use [BrandThemeConfig.defaultPreset] and apply any Cloudflare hex color overrides
 *    (`primary_hex`, `secondary_hex`, `background_hex`, `surface_hex`) when [applyCloudflareOverrides] is true.
 * 3. When `custom` is active (either as the brand's default theme or selected by the user), dynamically
 *    derive the full elevated surface & divider hierarchy from the buyer/owner's custom hex colors.
 */
fun resolveBrandPaletteSpec(
    brandConfig: BrandConfig,
    userThemePreset: String? = null,
    applyCloudflareOverrides: Boolean = true
): BrandPaletteSpec {
    val sanitizedTheme = brandConfig.theme.sanitized()
    val allowedUserPreset = if (brandConfig.ui.allowUserThemeSwitch) {
        userThemePreset?.trim()?.lowercase()?.takeIf {
            it == BrandThemeConfig.PRESET_MEEM_CLASSIC ||
                it == BrandThemeConfig.PRESET_MIDNIGHT_NAVY ||
                it == BrandThemeConfig.PRESET_VELVET_ROSE ||
                it == BrandThemeConfig.PRESET_CUSTOM
        }
    } else {
        null
    }

    val activePreset = allowedUserPreset ?: sanitizedTheme.defaultPreset

    if (activePreset == BrandThemeConfig.PRESET_CUSTOM) {
        val bg = sanitizedTheme.backgroundArgb()
        val surface = sanitizedTheme.surfaceArgb()
        val primary = sanitizedTheme.primaryArgb()
        val secondary = sanitizedTheme.secondaryArgb()
        // Keep elevated surfaces crisp neutral charcoal rather than tinting them with primary
        // (avoids muddy brown/rust washes on warm orange/red/yellow custom palettes).
        val elevated = blendArgb(surface, 0xFFFFFFFFL, 0.07f)
        val divider = blendArgb(surface, 0xFFFFFFFFL, 0.12f)
        return BrandPaletteSpec(
            presetKey = BrandThemeConfig.PRESET_CUSTOM,
            backgroundArgb = bg,
            surfaceArgb = surface,
            surfaceElevatedArgb = elevated,
            primaryArgb = primary,
            secondaryArgb = secondary,
            textPrimaryArgb = 0xFFF8FAFCL,
            textSecondaryArgb = 0xFFA1A8B6L,
            dividerArgb = divider
        )
    }

    val baseSpec = when (activePreset) {
        BrandThemeConfig.PRESET_VELVET_ROSE -> VelvetRosePaletteSpec
        BrandThemeConfig.PRESET_MIDNIGHT_NAVY -> MidnightNavyPaletteSpec
        else -> MeemClassicPaletteSpec
    }

    // If user explicitly switched away from the brand's default preset, keep that built-in preset intact
    val isUsingBrandDefaultPreset = allowedUserPreset == null || allowedUserPreset == sanitizedTheme.defaultPreset
    if (!applyCloudflareOverrides || !isUsingBrandDefaultPreset) {
        return baseSpec
    }

    val overriddenBg = sanitizedTheme.backgroundArgb()
    val overriddenSurface = sanitizedTheme.surfaceArgb()
    val overriddenPrimary = sanitizedTheme.primaryArgb()
    val overriddenSecondary = sanitizedTheme.secondaryArgb()
    val hasHexOverrides = overriddenBg != baseSpec.backgroundArgb ||
        overriddenSurface != baseSpec.surfaceArgb ||
        overriddenPrimary != baseSpec.primaryArgb ||
        overriddenSecondary != baseSpec.secondaryArgb

    return baseSpec.copy(
        backgroundArgb = overriddenBg,
        surfaceArgb = overriddenSurface,
        surfaceElevatedArgb = if (hasHexOverrides) blendArgb(overriddenSurface, overriddenPrimary, 0.14f) else baseSpec.surfaceElevatedArgb,
        primaryArgb = overriddenPrimary,
        secondaryArgb = overriddenSecondary,
        dividerArgb = if (hasHexOverrides) blendArgb(overriddenSurface, 0xFFFFFFFFL, 0.16f) else baseSpec.dividerArgb
    )
}

fun resolveBrandShapes(
    ui: BrandUiConfig,
    activePresetKey: String = BrandThemeConfig.PRESET_MEEM_CLASSIC
): BrandShapes {
    val style = resolveBrandStyle(activePresetKey, ui = ui)
    val buttonStyle = when (activePresetKey.trim().lowercase()) {
        BrandThemeConfig.PRESET_MIDNIGHT_NAVY -> BrandButtonShape.SHARP
        BrandThemeConfig.PRESET_VELVET_ROSE -> BrandButtonShape.PILL
        else -> ui.resolvedButtonShape()
    }
    return BrandShapes(
        buttonStyle = buttonStyle,
        buttonShape = style.buttonShape,
        chipShape = style.chipShape,
        cardShape = style.cardShape,
        cardRadiusDp = style.cardCornerDp
    )
}

@Composable
fun MeemTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    controlPlaneConfig: ControlPlaneConfig = LocalControlPlaneConfig.current,
    brandConfig: BrandConfig = LocalBrandConfig.current,
    userThemePreset: String? = null,
    useBrandThemeColors: Boolean = true,
    content: @Composable () -> Unit
) {
    val brandPalette = remember(
        brandConfig.theme,
        brandConfig.ui.allowUserThemeSwitch,
        userThemePreset,
        useBrandThemeColors
    ) {
        resolveBrandPaletteSpec(
            brandConfig = brandConfig,
            userThemePreset = userThemePreset,
            applyCloudflareOverrides = useBrandThemeColors
        ).toComposePalette()
    }

    val brandStyle = remember(
        brandPalette,
        brandConfig.ui.buttonShape,
        brandConfig.ui.cardRadiusDp,
        brandConfig.theme.customThemeName,
        brandConfig.appName
    ) {
        resolveBrandStyle(
            presetKey = brandPalette.presetKey,
            brandPalette = brandPalette,
            ui = brandConfig.ui,
            customDisplayName = brandConfig.theme.customThemeName,
            appName = brandConfig.resolvedAppName()
        )
    }

    // Synchronize snapshot-state-backed global AppColors & active app name immediately so every screen
    // (Mobile & TV, Rails, Hero Stages, Cards, Dialogs, Settings) updates instantaneously.
    BrandConfig.currentAppName = brandConfig.resolvedAppName()
    AppColors.applyTheme(brandPalette, brandStyle)
    SideEffect {
        BrandConfig.currentAppName = brandConfig.resolvedAppName()
        AppColors.applyTheme(brandPalette, brandStyle)
    }

    val brandShapes = remember(brandConfig.ui.buttonShape, brandConfig.ui.cardRadiusDp, brandPalette.presetKey) {
        resolveBrandShapes(brandConfig.ui, brandPalette.presetKey)
    }

    val colorScheme = remember(
        brandPalette,
        controlPlaneConfig.primaryAccentHex,
        controlPlaneConfig.surfaceColorHex,
        useBrandThemeColors,
        userThemePreset
    ) {
        val effectivePrimary = if (!useBrandThemeColors && userThemePreset == null) {
            controlPlaneConfig.primaryAccentColorArgb()?.let { Color(it) } ?: brandPalette.primary
        } else {
            brandPalette.primary
        }
        val effectiveSurface = if (!useBrandThemeColors && userThemePreset == null) {
            controlPlaneConfig.surfaceColorArgb()?.let { Color(it) } ?: brandPalette.surface
        } else {
            brandPalette.surface
        }
        darkColorScheme(
            primary = effectivePrimary,
            onPrimary = brandPalette.onPrimary,
            secondary = brandPalette.secondary,
            onSecondary = brandPalette.onSecondary,
            background = brandPalette.background,
            onBackground = brandPalette.textPrimary,
            surface = effectiveSurface,
            onSurface = brandPalette.textPrimary,
            surfaceVariant = brandPalette.surfaceElevated,
            onSurfaceVariant = brandPalette.textSecondary,
            outline = brandPalette.divider,
            error = ErrorColor
        )
    }

    val materialShapes = remember(brandShapes) {
        Shapes(
            small = RoundedCornerShape((brandShapes.cardRadiusDp.value * 0.65f).coerceAtLeast(4f).dp),
            medium = RoundedCornerShape(brandShapes.cardRadiusDp),
            large = RoundedCornerShape((brandShapes.cardRadiusDp.value + 4f).coerceAtMost(30f).dp)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = materialShapes
    ) {
        CompositionLocalProvider(
            LocalBrandPalette provides brandPalette,
            LocalBrandStyle provides brandStyle,
            LocalBrandShapes provides brandShapes,
            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = CairoFontFamily)
        ) {
            content()
        }
    }
}
