package com.eliteprime.app.ui.tv.core

import androidx.compose.foundation.ExperimentalFoundationApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalFoundationApi::class)
class MeemTvBringIntoViewSpecTest {

    private val spec = MeemTvBringIntoViewSpec(
        leadingMarginFraction = 0.06f,
        trailingMarginFraction = 0.08f,
        deadzonePx = 4f
    )

    @Test
    fun `item comfortably inside viewport produces zero scroll`() {
        val delta = spec.calculateScrollDistance(
            offset = 200f,
            size = 300f,
            containerSize = 1000f
        )
        assertEquals(0f, delta, 0.001f)
    }

    @Test
    fun `sub-deadzone offset produces zero scroll to prevent micro-vibration`() {
        // leadingMargin = 60f; offset = 57.5f -> rawDelta = -2.5f (< 4f deadzone)
        val delta = spec.calculateScrollDistance(
            offset = 57.5f,
            size = 300f,
            containerSize = 1000f
        )
        assertEquals(0f, delta, 0.001f)
    }

    @Test
    fun `item past trailing edge scrolls forward smoothly to trailing margin`() {
        // trailingMargin = 80f -> visibleEnd = 920f; trailingEdge = 980f -> delta = +60f
        val delta = spec.calculateScrollDistance(
            offset = 680f,
            size = 300f,
            containerSize = 1000f
        )
        assertEquals(60f, delta, 0.001f)
    }

    @Test
    fun `item past leading edge scrolls backward smoothly to leading margin`() {
        // leadingMargin = 60f; offset = -40f -> delta = -100f
        val delta = spec.calculateScrollDistance(
            offset = -40f,
            size = 300f,
            containerSize = 1000f
        )
        assertEquals(-100f, delta, 0.001f)
    }

    @Test
    fun `oversized item spanning entire viewport produces zero scroll`() {
        val delta = spec.calculateScrollDistance(
            offset = -50f,
            size = 1200f,
            containerSize = 1000f
        )
        assertEquals(0f, delta, 0.001f)
    }

    @Test
    fun `near-full-size item clamps margins symmetrically without oscillating`() {
        val delta = spec.calculateScrollDistance(
            offset = 10f,
            size = 980f,
            containerSize = 1000f
        )
        assertTrue(delta == 0f)
    }
}
