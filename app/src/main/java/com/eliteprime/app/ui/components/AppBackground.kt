package com.eliteprime.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    isTransparent: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val cleanBackgroundBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF0E131F),
                Color(0xFF0B0E14),
                Color(0xFF080A0F)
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
                    Modifier.background(cleanBackgroundBrush)
                }
            )
    ) {
        content()
    }
}
