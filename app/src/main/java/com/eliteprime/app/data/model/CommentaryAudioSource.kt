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

        fun createTestSources(primaryStreamUrl: String? = null): List<CommentaryAudioSource> {
            return listOf(
                defaultOriginal(),
                CommentaryAudioSource(
                    id = "208189",
                    name = "beIN SD 1 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208189",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "208190",
                    name = "beIN SD 2 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208190",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "208191",
                    name = "beIN SD 3 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208191",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "208192",
                    name = "beIN SD 4 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208192",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "208193",
                    name = "beIN SD 5 (Arabic)",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/208193",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "180321",
                    name = "STARZPLAY SPORTS 1",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/180321",
                    isDefault = false
                ),
                CommentaryAudioSource(
                    id = "180322",
                    name = "STARZPLAY SPORTS 2",
                    streamUrl = "https://ghost-con.my/timeshiftaccount/timeshiftghost/180322",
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
