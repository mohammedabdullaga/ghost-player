package com.eliteprime.app.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Detects an edge swipe gesture starting from the left border of the screen,
 * triggering [onBack] when the horizontal rightward swipe exceeds [threshold],
 * matching iOS and mobile browser back-gesture behavior.
 */
fun Modifier.edgeSwipeToBack(
    enabled: Boolean = true,
    edgeWidth: Dp = 44.dp,
    threshold: Dp = 75.dp,
    onBack: () -> Unit
): Modifier = composed {
    if (!enabled) return@composed this
    val density = LocalDensity.current
    val currentOnBack = rememberUpdatedState(onBack)
    val edgePx = with(density) { edgeWidth.toPx() }
    val thresholdPx = with(density) { threshold.toPx() }

    pointerInput(enabled) {
        awaitEachGesture {
            // Listen during Initial pass so edge gestures can be caught before inner children consume
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            if (down.position.x > edgePx) {
                return@awaitEachGesture
            }

            var totalDx = 0f
            var totalDy = 0f
            var isEdgeDrag = false
            val pointerId = down.id

            while (true) {
                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                val change = event.changes.find { it.id == pointerId } ?: break

                val drag = change.positionChange()
                totalDx += drag.x
                totalDy += drag.y

                // If user moves vertically more than horizontally early on, treat as vertical scroll
                if (!isEdgeDrag) {
                    if (abs(totalDy) > 20f && abs(totalDy) > abs(totalDx) * 1.5f) {
                        break
                    }
                    if (totalDx > 20f && abs(totalDx) > abs(totalDy)) {
                        isEdgeDrag = true
                    }
                }

                if (isEdgeDrag) {
                    change.consume()
                }

                if (!change.pressed) {
                    // Finger released
                    if (isEdgeDrag && totalDx >= thresholdPx) {
                        currentOnBack.value.invoke()
                    }
                    break
                }
            }
        }
    }
}
