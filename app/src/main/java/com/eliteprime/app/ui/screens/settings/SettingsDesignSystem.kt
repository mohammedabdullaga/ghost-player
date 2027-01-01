package com.eliteprime.app.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.eliteprime.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface

/**
 * Ground-up visual design system for MeeM TV Settings (shared across TV, Mobile, and Control Plane cards).
 * Inspired by modern Apple TV / Linear / Arc dark editorial surfaces:
 * - Full-bleed split canvas (no double-nested outer boxes)
 * - Unified hairline-bordered group cards with thin inset row dividers
 * - Custom spring-animated capsule toggles & recessed segmented pills
 * - Comfortable, non-blinding TV focus states (elevated graphite + crisp teal focus ring, zero scale vibration)
 */
object SettingsPalette {
    private val isClassic: Boolean
        get() = com.eliteprime.app.ui.theme.AppColors.isExactClassicDefault

    val RailBg: Color
        get() = if (isClassic) Color(0xFF080B11) else androidx.compose.ui.graphics.lerp(
            com.eliteprime.app.ui.theme.AppColors.Canvas, Color.Black, 0.25f
        )
    val CanvasBg: Color
        get() = if (isClassic) Color(0xFF0D111A) else com.eliteprime.app.ui.theme.AppColors.Canvas
    val GroupBg: Color
        get() = if (isClassic) Color(0xFF131926) else com.eliteprime.app.ui.theme.AppColors.CanvasElevated
    val GroupElevated: Color
        get() = if (isClassic) Color(0xFF192234) else com.eliteprime.app.ui.theme.AppColors.Surface
    val FocusSurface: Color
        get() = if (isClassic) Color(0xFF1D283D) else com.eliteprime.app.ui.theme.AppColors.SurfaceElevated
    val SegmentedTrack: Color
        get() = if (isClassic) Color(0xFF0A0E16) else androidx.compose.ui.graphics.lerp(
            com.eliteprime.app.ui.theme.AppColors.Canvas, Color.Black, 0.18f
        )
    val Hairline: Color
        get() = if (isClassic) Color(0x18FFFFFF) else com.eliteprime.app.ui.theme.AppColors.Outline
    val HairlineDivider: Color
        get() = if (isClassic) Color(0x10FFFFFF) else com.eliteprime.app.ui.theme.AppColors.Divider
    val Accent: Color
        get() = if (isClassic) Color(0xFF00D2C4) else com.eliteprime.app.ui.theme.AppColors.Brand
    val AccentBright: Color
        get() = if (isClassic) Color(0xFF3EF2E5) else com.eliteprime.app.ui.theme.AppColors.BrandStrong
    val AccentSoft: Color
        get() = Accent.copy(alpha = 0.14f)
    val AccentBorder: Color
        get() = Accent.copy(alpha = 0.42f)
    val InkOnAccent: Color
        get() = if (isClassic) {
            Color(0xFF041314)
        } else if (Accent.luminance() > 0.42f) {
            Color(0xFF041314)
        } else {
            Color.White
        }
    val Success: Color = Color(0xFF34D399)
    val SuccessSoft: Color = Color(0x1C34D399)
    val Warning: Color = Color(0xFFFBBF24)
    val WarningSoft: Color = Color(0x1CFBBF24)
    val Danger: Color = Color(0xFFF87171)
    val DangerSoft: Color = Color(0x1AF87171)
    val TextPrimary: Color
        get() = if (isClassic) Color(0xFFF4F7FB) else com.eliteprime.app.ui.theme.AppColors.TextPrimary
    val TextSecondary: Color
        get() = if (isClassic) Color(0xFFA6B2C6) else com.eliteprime.app.ui.theme.AppColors.TextSecondary
    val TextMuted: Color
        get() = if (isClassic) Color(0xFF6B788E) else com.eliteprime.app.ui.theme.AppColors.TextTertiary
}

/**
 * Editorial page header placed directly on the settings canvas (no boxed header container).
 */
@Composable
fun SettingsPageHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = SettingsPalette.TextPrimary,
                fontSize = if (isTv) 26.sp else 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp
            )
            Text(
                text = subtitle,
                color = SettingsPalette.TextSecondary,
                fontSize = if (isTv) 13.sp else 12.5.sp,
                lineHeight = 18.sp
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(16.dp))
            trailing()
        }
    }
}

/**
 * Sleek iOS/Apple-TV style capsule switch with smooth spring thumb motion.
 */
@Composable
fun SettingsCapsuleToggle(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = SettingsPalette.Accent
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) accentColor else Color(0xFF283246),
        animationSpec = tween(180),
        label = "toggleTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "toggleThumb"
    )

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .width(44.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
                width = 1.dp,
                color = if (checked) Color.White.copy(alpha = 0.24f) else SettingsPalette.Hairline,
                shape = CircleShape
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) Color.White else Color(0xFFD5DCE8))
        )
    }
}

/**
 * Unified grouped container card for cohesive rows without box-inside-box clutter.
 */
@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SettingsPalette.GroupBg,
    borderColor: Color = SettingsPalette.Hairline,
    cornerRadius: Dp? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val resolvedShape = if (cornerRadius != null) RoundedCornerShape(cornerRadius) else brandStyle.cardShape
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = containerColor,
        shape = resolvedShape,
        border = BorderStroke(brandStyle.borderWidthDp, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun SettingsRowDivider(startIndent: Dp = 56.dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = startIndent, end = 16.dp)
            .height(1.dp)
            .background(SettingsPalette.HairlineDivider)
    )
}

@Composable
fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title.uppercase(),
                color = SettingsPalette.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            )
            trailing?.invoke()
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = SettingsPalette.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
fun SettingsPillBadge(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = SettingsPalette.Accent,
    containerColor: Color = SettingsPalette.AccentSoft,
    borderColor: Color = Color.Transparent,
    dotColor: Color? = null
) {
    Surface(
        modifier = modifier,
        color = containerColor,
        shape = CircleShape,
        border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = text,
                color = textColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/**
 * Sleek pill action button supporting comfortable TV focus and crisp Mobile touch targets.
 */
@Composable
fun SettingsActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = false,
    isDestructive: Boolean = false,
    isTv: Boolean = false,
    enabled: Boolean = true,
    isLoading: Boolean = false
) {
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val accent = if (isDestructive) SettingsPalette.Danger else SettingsPalette.Accent

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        val bg = when {
            isPrimary && isFocused -> SettingsPalette.AccentBright
            isPrimary -> accent
            isDestructive && isFocused -> SettingsPalette.Danger
            isFocused -> SettingsPalette.FocusSurface
            isDestructive -> SettingsPalette.DangerSoft
            else -> SettingsPalette.GroupElevated
        }
        val fg = when {
            isPrimary -> SettingsPalette.InkOnAccent
            isDestructive && isFocused -> Color.White
            isDestructive -> SettingsPalette.Danger
            isFocused -> SettingsPalette.AccentBright
            else -> SettingsPalette.TextPrimary
        }
        TvSurface(
            onClick = { if (enabled && !isLoading) onClick() },
            modifier = modifier
                .height(38.dp)
                .alpha(if (enabled) 1f else 0.45f)
                .onFocusChanged { isFocused = it.isFocused },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = bg,
                focusedContainerColor = bg
            ),
            shape = ClickableSurfaceDefaults.shape(brandStyle.buttonShape),
            border = ClickableSurfaceDefaults.border(
                border = Border(
                    BorderStroke(
                        1.dp,
                        when {
                            isPrimary -> Color.Transparent
                            isDestructive -> SettingsPalette.Danger.copy(alpha = 0.35f)
                            else -> SettingsPalette.Hairline
                        }
                    )
                ),
                focusedBorder = Border(
                    BorderStroke(
                        1.8.dp,
                        if (isPrimary) Color.White else accent
                    )
                )
            )
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = fg,
                        strokeWidth = 2.dp
                    )
                } else if (icon != null) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                }
                Text(
                    text = label,
                    color = fg,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        val bg = when {
            isPrimary -> accent
            isDestructive -> SettingsPalette.DangerSoft
            else -> SettingsPalette.GroupElevated
        }
        val fg = when {
            isPrimary -> SettingsPalette.InkOnAccent
            isDestructive -> SettingsPalette.Danger
            else -> SettingsPalette.TextPrimary
        }
        Surface(
            onClick = { if (enabled && !isLoading) onClick() },
            enabled = enabled && !isLoading,
            modifier = modifier
                .height(38.dp)
                .alpha(if (enabled) 1f else 0.45f),
            color = bg,
            shape = brandStyle.buttonShape,
            border = if (isPrimary) null else BorderStroke(
                1.dp,
                if (isDestructive) SettingsPalette.Danger.copy(alpha = 0.35f) else SettingsPalette.Hairline
            )
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = fg,
                        strokeWidth = 2.dp
                    )
                } else if (icon != null) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                }
                Text(
                    text = label,
                    color = fg,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Interactive row designed to sit cleanly inside a [SettingsGroupCard].
 * On TV: elevates smoothly to [SettingsPalette.FocusSurface] with a crisp teal focus border and subtle
 * leading accent bar (never blinding solid white, zero scale vibration).
 */
@Composable
fun SettingsGroupRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = SettingsPalette.Accent,
    isDestructive: Boolean = false,
    enabled: Boolean = true,
    isTv: Boolean = false,
    valueText: String? = null,
    showChevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    val effectiveIconTint = if (isDestructive) SettingsPalette.Danger else iconTint
    val titleColor = if (isDestructive) SettingsPalette.Danger else SettingsPalette.TextPrimary

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = { if (enabled) onClick() },
            modifier = modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.5f)
                .onFocusChanged { isFocused = it.isFocused },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = SettingsPalette.FocusSurface
            ),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
            border = ClickableSurfaceDefaults.border(
                border = Border.None,
                focusedBorder = Border(
                    BorderStroke(
                        1.5.dp,
                        if (isDestructive) SettingsPalette.Danger else SettingsPalette.Accent
                    )
                )
            )
        ) {
            SettingsGroupRowBody(
                title = title,
                subtitle = subtitle,
                icon = icon,
                iconTint = if (isFocused && !isDestructive) SettingsPalette.AccentBright else effectiveIconTint,
                titleColor = titleColor,
                valueText = valueText,
                showChevron = showChevron,
                isFocused = isFocused,
                isDestructive = isDestructive,
                trailing = trailing
            )
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.5f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = enabled, onClick = onClick)
        ) {
            SettingsGroupRowBody(
                title = title,
                subtitle = subtitle,
                icon = icon,
                iconTint = effectiveIconTint,
                titleColor = titleColor,
                valueText = valueText,
                showChevron = showChevron,
                isFocused = false,
                isDestructive = isDestructive,
                trailing = trailing
            )
        }
    }
}

@Composable
private fun SettingsGroupRowBody(
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    iconTint: Color,
    titleColor: Color,
    valueText: String?,
    showChevron: Boolean,
    isFocused: Boolean,
    isDestructive: Boolean,
    trailing: (@Composable () -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            isDestructive -> SettingsPalette.DangerSoft
                            isFocused -> SettingsPalette.AccentSoft
                            else -> Color.White.copy(alpha = 0.05f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = if (isFocused) SettingsPalette.TextSecondary else SettingsPalette.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailing != null) {
            trailing()
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!valueText.isNullOrBlank()) {
                    Text(
                        text = valueText,
                        color = if (isFocused) SettingsPalette.AccentBright else SettingsPalette.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showChevron) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = if (isFocused) SettingsPalette.Accent else SettingsPalette.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Recessed pill segmented selector (for Language, Content Filter, Subtitle Size, etc.).
 */
@Composable
fun <T> SettingsSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SettingsPalette.SegmentedTrack,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SettingsPalette.Hairline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                if (isTv) {
                    var isFocused by remember { mutableStateOf(false) }
                    val bg = when {
                        isSelected && isFocused -> SettingsPalette.AccentBright
                        isSelected -> SettingsPalette.Accent
                        isFocused -> SettingsPalette.FocusSurface
                        else -> Color.Transparent
                    }
                    val fg = when {
                        isSelected -> SettingsPalette.InkOnAccent
                        isFocused -> SettingsPalette.TextPrimary
                        else -> SettingsPalette.TextSecondary
                    }
                    TvSurface(
                        onClick = { onSelect(value) },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .onFocusChanged { isFocused = it.isFocused },
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = bg,
                            focusedContainerColor = bg
                        ),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                        border = ClickableSurfaceDefaults.border(
                            border = Border.None,
                            focusedBorder = Border(
                                BorderStroke(
                                    1.6.dp,
                                    if (isSelected) Color.White else SettingsPalette.Accent
                                )
                            )
                        )
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = fg,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = { onSelect(value) },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        color = if (isSelected) SettingsPalette.Accent else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) SettingsPalette.InkOnAccent else SettingsPalette.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Circular color swatch with crisp selection ring and checkmark (used in Cinema Subtitles Studio).
 */
@Composable
fun SettingsColorSwatch(
    swatchColor: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false
) {
    val checkTint = if (swatchColor.alpha < 0.3f || swatchColor.luminance() < 0.45f) Color.White else Color.Black

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isTv) {
            var isFocused by remember { mutableStateOf(false) }
            TvSurface(
                onClick = onClick,
                modifier = Modifier
                    .size(40.dp)
                    .onFocusChanged { isFocused = it.isFocused },
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    focusedContainerColor = SettingsPalette.FocusSurface
                ),
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                border = ClickableSurfaceDefaults.border(
                    border = Border(
                        BorderStroke(
                            if (selected) 2.dp else 1.dp,
                            if (selected) SettingsPalette.Accent else SettingsPalette.Hairline
                        )
                    ),
                    focusedBorder = Border(BorderStroke(2.2.dp, SettingsPalette.AccentBright))
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(
                            if (swatchColor == Color.Transparent) SettingsPalette.SegmentedTrack else swatchColor
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = label,
                            tint = checkTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) SettingsPalette.Accent else SettingsPalette.Hairline,
                        shape = CircleShape
                    )
                    .clickable(onClick = onClick)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(
                            if (swatchColor == Color.Transparent) SettingsPalette.SegmentedTrack else swatchColor
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = label,
                            tint = checkTint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        Text(
            text = label,
            color = if (selected) SettingsPalette.TextPrimary else SettingsPalette.TextMuted,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

private data class ThemePresetCardSpec(
    val presetKey: String,
    @StringRes val titleRes: Int,
    val customTitle: String? = null,
    @StringRes val badgeRes: Int?,
    @StringRes val subtitleRes: Int,
    @StringRes val styleLabelRes: Int,
    val canvasColor: Color,
    val gradientTop: Color,
    val surfaceColor: Color,
    val primaryColor: Color,
    val secondaryColor: Color,
    val previewCardRadius: Dp,
    val previewPillFull: Boolean,
    val accentStyle: com.eliteprime.app.ui.theme.SectionAccentStyle
)

private val MEEM_THEME_CARD_SPECS = listOf(
    ThemePresetCardSpec(
        presetKey = com.eliteprime.app.domain.model.BrandThemeConfig.PRESET_MEEM_CLASSIC,
        titleRes = R.string.theme_meem_classic_title,
        badgeRes = null,
        subtitleRes = R.string.theme_meem_classic_subtitle,
        styleLabelRes = R.string.theme_meem_classic_style,
        canvasColor = Color(0xFF0B0E14),
        gradientTop = Color(0xFF0E2228),
        surfaceColor = Color(0xFF1A202C),
        primaryColor = Color(0xFF00D2C4),
        secondaryColor = Color(0xFF00E5FF),
        previewCardRadius = 14.dp,
        previewPillFull = true,
        accentStyle = com.eliteprime.app.ui.theme.SectionAccentStyle.NONE
    ),
    ThemePresetCardSpec(
        presetKey = com.eliteprime.app.domain.model.BrandThemeConfig.PRESET_MIDNIGHT_NAVY,
        titleRes = R.string.theme_midnight_title,
        badgeRes = null,
        subtitleRes = R.string.theme_midnight_subtitle,
        styleLabelRes = R.string.theme_midnight_style,
        canvasColor = Color(0xFF090E1A),
        gradientTop = Color(0xFF132752),
        surfaceColor = Color(0xFF111A2E),
        primaryColor = Color(0xFF38BDF8),
        secondaryColor = Color(0xFFF59E0B),
        previewCardRadius = 14.dp,
        previewPillFull = true,
        accentStyle = com.eliteprime.app.ui.theme.SectionAccentStyle.NONE
    ),
    ThemePresetCardSpec(
        presetKey = com.eliteprime.app.domain.model.BrandThemeConfig.PRESET_VELVET_ROSE,
        titleRes = R.string.theme_velvet_title,
        badgeRes = null,
        subtitleRes = R.string.theme_velvet_subtitle,
        styleLabelRes = R.string.theme_velvet_style,
        canvasColor = Color(0xFF140B14),
        gradientTop = Color(0xFF351335),
        surfaceColor = Color(0xFF221322),
        primaryColor = Color(0xFFE879A9),
        secondaryColor = Color(0xFFE6C29F),
        previewCardRadius = 14.dp,
        previewPillFull = true,
        accentStyle = com.eliteprime.app.ui.theme.SectionAccentStyle.NONE
    )
)

/**
 * Interactive visual theme card selector displaying each theme's real color palette,
 * atmospheric backdrop gradient, corner geometry, section accent emblem, and button silhouette.
 * Automatically surfaces the buyer/owner's Custom Brand Theme card whenever custom colors are
 * configured in the Control Panel and highlights whichever preset is the active default.
 */
@Composable
fun ThemePresetCardsPicker(
    selectedPreset: String,
    onSelect: (String) -> Unit,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val brandConfig = com.eliteprime.app.ui.theme.LocalBrandConfig.current
    val themeSpecs = remember(brandConfig.theme, brandConfig.ui, brandConfig.appName) {
        val defaultPreset = brandConfig.theme.sanitized().defaultPreset
        val baseSpecs = MEEM_THEME_CARD_SPECS.map { spec ->
            spec.copy(
                badgeRes = if (spec.presetKey == defaultPreset) R.string.theme_meem_classic_badge else null
            )
        }
        if (brandConfig.theme.isCustomThemeConfigured()) {
            val bg = Color(brandConfig.theme.backgroundArgb())
            val surface = Color(brandConfig.theme.surfaceArgb())
            val primary = Color(brandConfig.theme.primaryArgb())
            val secondary = Color(brandConfig.theme.secondaryArgb())
            val btnShape = brandConfig.ui.resolvedButtonShape()
            val resolvedCustomTitle = brandConfig.theme.customThemeName.trim().ifBlank {
                if (brandConfig.isCustomBrandName()) "${brandConfig.resolvedAppName()} Theme" else null
            }
            val customSpec = ThemePresetCardSpec(
                presetKey = com.eliteprime.app.domain.model.BrandThemeConfig.PRESET_CUSTOM,
                titleRes = R.string.theme_custom_title,
                customTitle = resolvedCustomTitle,
                badgeRes = if (defaultPreset == com.eliteprime.app.domain.model.BrandThemeConfig.PRESET_CUSTOM) {
                    R.string.theme_meem_classic_badge
                } else {
                    null
                },
                subtitleRes = R.string.theme_custom_subtitle,
                styleLabelRes = R.string.theme_custom_style,
                canvasColor = bg,
                gradientTop = androidx.compose.ui.graphics.lerp(bg, primary, 0.28f),
                surfaceColor = surface,
                primaryColor = primary,
                secondaryColor = secondary,
                previewCardRadius = 14.dp,
                previewPillFull = btnShape == com.eliteprime.app.domain.model.BrandButtonShape.PILL,
                accentStyle = com.eliteprime.app.ui.theme.SectionAccentStyle.NONE
            )
            if (defaultPreset == com.eliteprime.app.domain.model.BrandThemeConfig.PRESET_CUSTOM) {
                listOf(customSpec) + baseSpecs
            } else {
                baseSpecs + customSpec
            }
        } else {
            baseSpecs
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val useHorizontalRow = isTv || maxWidth >= 500.dp
        if (useHorizontalRow) {
            if (themeSpecs.size <= 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    themeSpecs.forEach { spec ->
                        ThemePresetVisualCard(
                            spec = spec,
                            selected = selectedPreset == spec.presetKey,
                            isTv = isTv,
                            compactHorizontal = false,
                            onClick = { onSelect(spec.presetKey) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    themeSpecs.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { spec ->
                                ThemePresetVisualCard(
                                    spec = spec,
                                    selected = selectedPreset == spec.presetKey,
                                    isTv = isTv,
                                    compactHorizontal = false,
                                    onClick = { onSelect(spec.presetKey) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                themeSpecs.forEach { spec ->
                    ThemePresetVisualCard(
                        spec = spec,
                        selected = selectedPreset == spec.presetKey,
                        isTv = false,
                        compactHorizontal = true,
                        onClick = { onSelect(spec.presetKey) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePresetVisualCard(
    spec: ThemePresetCardSpec,
    selected: Boolean,
    isTv: Boolean,
    compactHorizontal: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(spec.previewCardRadius + 4.dp)
    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        val borderColor = when {
            isFocused -> spec.primaryColor
            selected -> spec.primaryColor.copy(alpha = 0.85f)
            else -> SettingsPalette.Hairline
        }
        TvSurface(
            onClick = onClick,
            modifier = modifier.onFocusChanged { isFocused = it.isFocused },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
            shape = ClickableSurfaceDefaults.shape(cardShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = spec.canvasColor,
                focusedContainerColor = spec.canvasColor
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(if (selected) 2.dp else 1.dp, borderColor)),
                focusedBorder = Border(BorderStroke(2.5.dp, spec.primaryColor))
            )
        ) {
            ThemePresetCardBody(spec = spec, selected = selected, compactHorizontal = false)
        }
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = cardShape,
            color = spec.canvasColor,
            border = BorderStroke(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) spec.primaryColor else SettingsPalette.Hairline
            )
        ) {
            ThemePresetCardBody(spec = spec, selected = selected, compactHorizontal = compactHorizontal)
        }
    }
}

@Composable
private fun ThemePresetCardBody(
    spec: ThemePresetCardSpec,
    selected: Boolean,
    compactHorizontal: Boolean
) {
    if (compactHorizontal) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(spec.gradientTop, spec.canvasColor)
                    )
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ThemeMiniUiPreview(
                spec = spec,
                modifier = Modifier
                    .width(98.dp)
                    .height(64.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeCardHeaderRow(spec = spec, selected = selected)
                Text(
                    text = "${stringResource(spec.subtitleRes)} · ${stringResource(spec.styleLabelRes)}",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ThemeSwatchRow(spec = spec)
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(spec.gradientTop, spec.canvasColor)
                    )
                )
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemeMiniUiPreview(
                spec = spec,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                ThemeCardHeaderRow(spec = spec, selected = selected)
                Text(
                    text = stringResource(spec.subtitleRes),
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(spec.styleLabelRes),
                    color = spec.secondaryColor.copy(alpha = 0.92f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ThemeSwatchRow(spec = spec)
        }
    }
}

@Composable
private fun ThemeMiniUiPreview(
    spec: ThemePresetCardSpec,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(spec.previewCardRadius)
    val buttonShape = if (spec.previewPillFull) CircleShape else RoundedCornerShape((spec.previewCardRadius.value * 0.65f).dp)
    val isTopNavbarTheme = spec.presetKey == com.eliteprime.app.domain.model.BrandThemeConfig.PRESET_VELVET_ROSE
    Box(
        modifier = modifier
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    listOf(spec.surfaceColor, spec.canvasColor)
                )
            )
            .border(1.dp, spec.primaryColor.copy(alpha = 0.35f), cardShape)
            .padding(7.dp)
    ) {
        if (isTopNavbarTheme) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Mini floating top navbar (exclusive to Velvet Rose)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(spec.canvasColor.copy(alpha = 0.80f))
                        .border(0.6.dp, spec.secondaryColor.copy(alpha = 0.32f), CircleShape)
                        .padding(horizontal = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(14.dp)
                            .clip(CircleShape)
                            .background(spec.primaryColor)
                    )
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(10.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(10.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f))
                    )
                }

                // Shared unified hero + cards silhouette
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape((spec.previewCardRadius.value * 0.6f).dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    spec.primaryColor.copy(alpha = 0.28f),
                                    spec.secondaryColor.copy(alpha = 0.20f)
                                )
                            )
                        )
                        .border(0.7.dp, spec.secondaryColor.copy(alpha = 0.32f), RoundedCornerShape((spec.previewCardRadius.value * 0.6f).dp))
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(24.dp)
                                .clip(buttonShape)
                                .background(spec.primaryColor)
                        )
                        Box(
                            modifier = Modifier
                                .height(5.dp)
                                .width(16.dp)
                                .clip(buttonShape)
                                .background(spec.secondaryColor.copy(alpha = 0.75f))
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(13.dp)
                                .clip(RoundedCornerShape((spec.previewCardRadius.value * 0.45f).dp))
                                .background(spec.surfaceColor)
                                .border(
                                    0.7.dp,
                                    Color.White.copy(alpha = 0.14f),
                                    RoundedCornerShape((spec.previewCardRadius.value * 0.45f).dp)
                                )
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Mini Sidebar Rail
                Column(
                    modifier = Modifier
                        .width(12.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape((spec.previewCardRadius.value * 0.5f).dp))
                        .background(spec.canvasColor.copy(alpha = 0.78f))
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(spec.primaryColor)
                    )
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.30f))
                    )
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                    )
                }

                // Shared unified hero + cards silhouette
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(RoundedCornerShape((spec.previewCardRadius.value * 0.6f).dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        spec.primaryColor.copy(alpha = 0.28f),
                                        spec.secondaryColor.copy(alpha = 0.20f)
                                    )
                                )
                            )
                            .border(0.7.dp, spec.secondaryColor.copy(alpha = 0.32f), RoundedCornerShape((spec.previewCardRadius.value * 0.6f).dp))
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(10.dp)
                                    .width(28.dp)
                                    .clip(buttonShape)
                                    .background(spec.primaryColor)
                            )
                            Box(
                                modifier = Modifier
                                    .height(6.dp)
                                    .width(18.dp)
                                    .clip(buttonShape)
                                    .background(spec.secondaryColor.copy(alpha = 0.75f))
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(18.dp)
                                    .clip(RoundedCornerShape((spec.previewCardRadius.value * 0.45f).dp))
                                    .background(spec.surfaceColor)
                                    .border(
                                        0.7.dp,
                                        Color.White.copy(alpha = 0.14f),
                                        RoundedCornerShape((spec.previewCardRadius.value * 0.45f).dp)
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeCardHeaderRow(
    spec: ThemePresetCardSpec,
    selected: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            val brandConfig = com.eliteprime.app.ui.theme.LocalBrandConfig.current
            val resolvedTitle = spec.customTitle ?: if (spec.titleRes == R.string.theme_meem_classic_title) {
                stringResource(spec.titleRes, brandConfig.resolvedClassicThemeBrandPrefix())
            } else {
                stringResource(spec.titleRes)
            }
            Text(
                text = resolvedTitle,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (spec.badgeRes != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(spec.primaryColor.copy(alpha = 0.18f))
                        .border(0.8.dp, spec.primaryColor.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = stringResource(spec.badgeRes),
                        color = spec.primaryColor,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(spec.primaryColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Selected",
                    tint = if (spec.primaryColor.luminance() > 0.42f) spec.canvasColor else Color.White,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun ThemeSwatchRow(spec: ThemePresetCardSpec) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(spec.canvasColor, spec.surfaceColor, spec.primaryColor, spec.secondaryColor).forEach { swatch ->
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            )
        }
    }
}
