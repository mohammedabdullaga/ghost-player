package com.eliteprime.app.player.playback

import androidx.media3.common.util.UnstableApi
import com.eliteprime.app.player.PlayerError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@UnstableApi
class PlayerErrorClassifierTest {

    private fun httpCodeException(code: Int): Throwable {
        return RuntimeException(
            "Source error",
            IOException("InvalidResponseCodeException: Response code: $code")
        )
    }

    @Test
    fun `xtream connection limit codes classify as PROVIDER_LIMIT`() {
        listOf(458, 460, 461, 462, 509).forEach { code ->
            val err = httpCodeException(code)
            assertEquals(
                "Expected HTTP $code to classify as PROVIDER_LIMIT",
                PlaybackErrorCategory.PROVIDER_LIMIT,
                PlayerErrorClassifier.classify(err)
            )
            assertTrue(
                "Expected HTTP $code to map to PlayerError.ProviderLimitError",
                PlayerError.fromException(err) is PlayerError.ProviderLimitError
            )
        }
    }

    @Test
    fun `HTTP 404 classifies as EMPTY_RESPONSE, 401 and 403 as HTTP_AUTH, and 502 as HTTP_SERVER`() {
        assertEquals(PlaybackErrorCategory.EMPTY_RESPONSE, PlayerErrorClassifier.classify(httpCodeException(404)))
        assertEquals(PlaybackErrorCategory.HTTP_AUTH, PlayerErrorClassifier.classify(httpCodeException(401)))
        assertEquals(PlaybackErrorCategory.HTTP_AUTH, PlayerErrorClassifier.classify(httpCodeException(403)))
        assertEquals(PlaybackErrorCategory.HTTP_SERVER, PlayerErrorClassifier.classify(httpCodeException(502)))
    }
}
