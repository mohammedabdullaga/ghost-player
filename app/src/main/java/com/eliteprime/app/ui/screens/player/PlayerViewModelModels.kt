package com.eliteprime.app.ui.screens.player

import androidx.annotation.StringRes
import com.eliteprime.app.R

data class ResumePromptState(
    val show: Boolean = false,
    val positionMs: Long = 0L,
    val title: String = ""
)

enum class AspectRatio(val modeName: String, @param:StringRes val labelResId: Int) {
    FIT("Fit", R.string.player_aspect_fit),
    FILL("Fill", R.string.player_aspect_fill),
    ZOOM("Zoom", R.string.player_aspect_zoom),
    MATCH_PARENT("Stretch", R.string.player_aspect_fill)
}
