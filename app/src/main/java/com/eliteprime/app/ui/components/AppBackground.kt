package com.eliteprime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandStyle

@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    isTransparent: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val style = LocalBrandStyle.current
    val palette = LocalBrandPalette.current
    val primaryGlow = palette.primary.copy(alpha = 0.08f)
    val secondaryGlow = palette.secondary.copy(alpha = 0.06f)

    val cleanBackgroundBrush = remember(
        style.backgroundGradientTop,
        style.backgroundGradientMid,
        style.backgroundGradientBottom
    ) {
        Brush.verticalGradient(
            colors = listOf(
                style.backgroundGradientTop,
                style.backgroundGradientMid,
                style.backgroundGradientBottom
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (isTransparent) {
                    Modifier.background(Color.Transparent)
                } else {
                    Modifier
                        .background(cleanBackgroundBrush)
                        .drawWithCache {
                            val w = size.width
                            val h = size.height
                            val maxDim = maxOf(w, h)
                            val primaryBrush = if (w > 0f && h > 0f) {
                                Brush.radialGradient(
                                    colors = listOf(primaryGlow, Color.Transparent),
                                    center = Offset(w * 0.14f, h * 0.08f),
                                    radius = maxDim * 0.62f
                                )
                            } else {
                                null
                            }
                            val secondaryBrush = if (w > 0f && h > 0f) {
                                Brush.radialGradient(
                                    colors = listOf(secondaryGlow, Color.Transparent),
                                    center = Offset(w * 0.88f, h * 0.12f),
                                    radius = maxDim * 0.50f
                                )
                            } else {
                                null
                            }
                            onDrawBehind {
                                primaryBrush?.let { drawRect(brush = it) }
                                secondaryBrush?.let { drawRect(brush = it) }
                            }
                        }
                }
            )
    ) {
        content()
    }
}
