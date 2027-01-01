package com.eliteprime.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandStyle
import com.eliteprime.app.ui.theme.LocalControlPlaneConfig

/**
 * Display modes for [MeemLogo]:
 * - [WORDMARK]: Full horizontal brand logo for wide slots (top bars, login, profile picker, expanded rail, watermark).
 * - [COMPACT_MARK]: Square brand monogram badge for narrow/square containers (collapsed TV rail) so wide 4:1 logos
 *   are never squashed into unreadable strips.
 */
enum class MeemLogoVariant {
    WORDMARK,
    COMPACT_MARK
}

@Composable
fun MeemLogo(
    modifier: Modifier = Modifier,
    height: Dp? = null,
    maxWidth: Dp? = null,
    variant: MeemLogoVariant = MeemLogoVariant.WORDMARK,
    textSize: TextUnit = 20.sp,
    useImage: Boolean = true,
    compactShape: Shape? = null,
    brandConfigOverride: BrandConfig? = null
) {
    val brandConfig = brandConfigOverride ?: LocalBrandConfig.current
    val controlConfig = LocalControlPlaneConfig.current
    val palette = LocalBrandPalette.current
    val brandStyle = LocalBrandStyle.current
    val displayName = brandConfig.resolvedAppName()
    val remoteLogoUrl = brandConfig.resolvedInsideLogoUrl() ?: controlConfig.resolvedInAppLogoUrl()
    val accentColor = palette.primary
    val isCustomBrand = brandConfig.isCustomBrandName()
    var remoteLogoFailed by remember(remoteLogoUrl) { mutableStateOf(false) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        if (variant == MeemLogoVariant.COMPACT_MARK) {
            val badgeSize = height ?: 36.dp
            val resolvedShape = compactShape ?: brandStyle.navItemShape
            val monogramFontSize = (badgeSize.value * 0.50f).coerceIn(13f, 24f).sp
            Box(
                modifier = modifier
                    .size(badgeSize)
                    .clip(resolvedShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(palette.primary, palette.secondary)
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.24f),
                        shape = resolvedShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = brandConfig.resolvedBrandMonogram(),
                    color = palette.onPrimary,
                    fontSize = monogramFontSize,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
            return@CompositionLocalProvider
        }

        val resolvedHeight = height ?: (textSize.value * 1.5f).dp
        val resolvedMaxWidth = maxWidth ?: (resolvedHeight * 5.0f)

        if (useImage && !remoteLogoUrl.isNullOrBlank() && !remoteLogoFailed) {
            AsyncImage(
                model = remoteLogoUrl,
                contentDescription = displayName,
                onError = { remoteLogoFailed = true },
                modifier = modifier
                    .height(resolvedHeight)
                    .widthIn(max = resolvedMaxWidth),
                contentScale = ContentScale.Fit
            )
        } else if (useImage && !isCustomBrand) {
            Image(
                painter = painterResource(id = R.drawable.app_logo),
                contentDescription = displayName,
                modifier = modifier
                    .height(resolvedHeight)
                    .widthIn(max = resolvedMaxWidth),
                contentScale = ContentScale.Fit
            )
        } else {
            val parts = remember(displayName) { displayName.split(" ", limit = 2) }
            val fallbackTextSize = if (height != null) {
                (height.value * 0.62f).coerceIn(14f, 28f).sp
            } else {
                textSize
            }
            val badgeSize = (resolvedHeight * 0.92f).coerceIn(22.dp, 38.dp)
            Row(
                modifier = modifier.widthIn(max = resolvedMaxWidth),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (useImage) {
                    Box(
                        modifier = Modifier
                            .size(badgeSize)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(palette.primary, palette.secondary)
                                )
                            )
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = brandConfig.resolvedBrandMonogram(),
                            color = palette.onPrimary,
                            fontSize = (badgeSize.value * 0.52f).coerceIn(12f, 20f).sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = parts.firstOrNull().orEmpty().ifBlank { displayName },
                        fontSize = fallbackTextSize,
                        color = palette.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (parts.size > 1 && parts[1].isNotBlank()) {
                        Text(
                            text = " ${parts[1]}",
                            fontSize = fallbackTextSize,
                            color = accentColor,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
