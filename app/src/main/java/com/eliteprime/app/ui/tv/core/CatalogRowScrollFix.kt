@file:Suppress("DEPRECATION")

package com.eliteprime.app.ui.tv.core

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.relocation.BringIntoViewResponder
import androidx.compose.foundation.relocation.bringIntoViewResponder
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import kotlin.math.abs

/**
 * Vibration-free [BringIntoViewSpec] for Android TV lazy lists & grids.
 *
 * Compose Foundation 1.7+ defaults TV devices to `PivotBringIntoViewSpec` (which snaps every
 * focused item to a rigid 30% line on every frame). When combined with focus scale animations or
 * nested LazyRow-in-LazyColumn layouts, that rigid pivot causes continuous micro-scrolling and
 * visible viewport vibration on every D-pad press.
 *
 * This spec keeps a comfortable safe margin inside the viewport and returns `0f` whenever the
 * focused item is already comfortably visible (or within a sub-pixel deadzone), guaranteeing rock-
 * steady vertical stability during horizontal browsing and smooth single-step scrolling when
 * moving into off-screen rows/cards.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
class MeemTvBringIntoViewSpec(
    private val leadingMarginFraction: Float = 0.06f,
    private val trailingMarginFraction: Float = 0.08f,
    private val deadzonePx: Float = 4f
) : BringIntoViewSpec {

    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float
    ): Float {
        if (containerSize <= 0f || size <= 0f) return 0f

        val maxMargin = ((containerSize - size) / 2f).coerceAtLeast(0f)
        val leadingMargin = (containerSize * leadingMarginFraction).coerceAtMost(maxMargin)
        val trailingMargin = (containerSize * trailingMarginFraction).coerceAtMost(maxMargin)

        val leadingEdge = offset
        val trailingEdge = offset + size
        val visibleStart = leadingMargin
        val visibleEnd = containerSize - trailingMargin

        val rawDelta = when {
            // Item is taller/wider than the viewport and already spans it -> do not jump
            leadingEdge <= 0f && trailingEdge >= containerSize -> 0f
            // Item is already comfortably inside the safe viewport margins -> zero movement
            leadingEdge >= visibleStart && trailingEdge <= visibleEnd -> 0f
            // Item is near or past the leading edge (top/left)
            leadingEdge < visibleStart -> leadingEdge - visibleStart
            // Item is near or past the trailing edge (bottom/right)
            trailingEdge > visibleEnd -> trailingEdge - visibleEnd
            else -> 0f
        }

        return if (abs(rawDelta) < deadzonePx) 0f else rawDelta
    }
}

/**
 * Prevents a parent scrollable (e.g. LazyColumn) from micro-scrolling vertically
 * when D-pad focus moves between children of an inner horizontal row (e.g. LazyRow).
 *
 * Works by replacing the per-card BringIntoView rect with the full height of this
 * container, so the parent only scrolls once to ensure the whole row section is visible.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.suppressParentVerticalScroll(): Modifier = composed {
    var height by remember { mutableFloatStateOf(0f) }

    this
        .onSizeChanged { height = it.height.toFloat() }
        .bringIntoViewResponder(object : BringIntoViewResponder {
            override fun calculateRectForParent(localRect: Rect): Rect {
                if (height <= 0f) return localRect
                return Rect(localRect.left, 0f, localRect.right, height)
            }

            override suspend fun bringChildIntoView(localRect: () -> Rect?) {
                // No-op: horizontal scrolling is handled by the inner LazyRow.
            }
        })
}
