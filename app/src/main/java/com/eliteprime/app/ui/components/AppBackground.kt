package com.eliteprime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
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
    val isVelvetRose = palette.isVelvetRose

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
                        .then(
                            if (isVelvetRose) {
                                // Boutique Velvet Rose & Champagne ambient radial glow (strictly scoped to velvet_rose)
                                Modifier.drawBehind {
                                    val w = size.width
                                    val h = size.height
                                    if (w > 0f && h > 0f) {
                                        drawRect(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    palette.primary.copy(alpha = 0.085f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(w * 0.14f, h * 0.08f),
                                                radius = maxOf(w, h) * 0.62f
                                            )
                                        )
                                        drawRect(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    palette.secondary.copy(alpha = 0.065f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(w * 0.88f, h * 0.12f),
                                                radius = maxOf(w, h) * 0.50f
                                            )
                                        )
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                }
            )
    ) {
        content()
    }
}
