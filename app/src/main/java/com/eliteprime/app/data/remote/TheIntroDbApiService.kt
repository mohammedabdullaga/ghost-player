package com.eliteprime.app.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * TheIntroDB v4 public read-only API.
 * Base URL: https://api.theintrodb.org/v4/
 * No authentication or API key is required for GET /media.
 */
interface TheIntroDbApiService {
    @GET("media")
    suspend fun getMediaSegments(
        @Query("tmdb_id") tmdbId: Int,
        @Query("season") season: Int? = null,
        @Query("episode") episode: Int? = null,
        @Query("duration_ms") durationMs: Long? = null
    ): Response<TheIntroDbResponse>
}

data class TheIntroDbResponse(
    @SerializedName("tvdb_id") val tvdbId: Int? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("season") val season: Int? = null,
    @SerializedName("episode") val episode: Int? = null,
    @SerializedName("intro") val intro: List<TheIntroDbSegment>? = null,
    @SerializedName("recap") val recap: List<TheIntroDbSegment>? = null,
    @SerializedName("credits") val credits: List<TheIntroDbSegment>? = null,
    @SerializedName("preview") val preview: List<TheIntroDbSegment>? = null
)

data class TheIntroDbSegment(
    @SerializedName("start_ms") val startMs: Long? = null,
    @SerializedName("end_ms") val endMs: Long? = null
)
