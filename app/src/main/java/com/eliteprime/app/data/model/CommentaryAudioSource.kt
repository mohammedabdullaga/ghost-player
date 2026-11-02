package com.eliteprime.app.data.model

data class CommentaryAudioSource(
    val id: String,
    val name: String,
    val streamUrl: String,
    val isDefault: Boolean = false
) {
    companion object {
        fun defaultOriginal(): CommentaryAudioSource = CommentaryAudioSource(
            id = "original",
            name = "LIVE COMMENTARY (Original)",
            streamUrl = "",
            isDefault = true
        )

        fun crowdOnly(): CommentaryAudioSource = CommentaryAudioSource(
            id = "crowd",
            name = "CROWD ONLY",
            streamUrl = "",
            isDefault = false
        )

        fun createTestSources(primaryStreamUrl: String? = null): List<CommentaryAudioSource> {
            return listOf(
                defaultOriginal(),
                crowdOnly(),
                CommentaryAudioSource(
                    id = "208187",
                    name = "beIN SD 1 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208187",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "208189",
                    name = "beIN SD 2 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208189",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "208190",
                    name = "beIN SD 3 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208190",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "208191",
                    name = "beIN SD 4 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208191",
                    isDefault = false
                )
            )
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
