package com.eliteprime.app.data.model

import com.eliteprime.app.domain.model.BrandConfig

data class CommentaryAudioSource(
    val id: String,
    val name: String,
    val streamUrl: String,
    val isDefault: Boolean = false,
    val shortLabel: String = ""
) {
    companion object {
        fun defaultOriginal(): CommentaryAudioSource = CommentaryAudioSource(
            id = "original",
            name = "LIVE COMMENTARY (Original)",
            streamUrl = "",
            isDefault = true,
            shortLabel = "Original"
        )

        /**
         * Builds the live Commentary Studio channel list dynamically from Cloudflare Control Panel config.
         * Always keeps [defaultOriginal] as the first option so users can return to original audio anytime.
         */
        fun fromBrandConfig(brandConfig: BrandConfig): List<CommentaryAudioSource> {
            val dynamicChannels = brandConfig.commentaryStudio
                .enabledChannels()
                .mapNotNull { channel ->
                    val safeUrl = channel.resolvedStreamUrl() ?: return@mapNotNull null
                    CommentaryAudioSource(
                        id = if (channel.id > 0) channel.id.toString() else safeUrl,
                        name = channel.name,
                        streamUrl = safeUrl,
                        isDefault = false,
                        shortLabel = channel.shortLabel
                    )
                }
            return listOf(defaultOriginal()) + dynamicChannels
        }

        /**
         * Minimal fallback when no remote config is supplied (no hardcoded server URLs or credentials).
         */
        fun createTestSources(primaryStreamUrl: String? = null): List<CommentaryAudioSource> {
            return listOf(defaultOriginal())
        }

        fun buildCommentaryUrl(primaryUrl: String?, targetFilename: String): String {
            if (primaryUrl.isNullOrBlank()) return targetFilename
            val lastSlash = primaryUrl.lastIndexOf('/')
            return if (lastSlash != -1) {
                primaryUrl.substring(0, lastSlash + 1) + targetFilename
            } else {
                targetFilename
            }
        }
    }
}
