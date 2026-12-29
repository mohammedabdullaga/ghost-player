package com.eliteprime.app.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Public ESPN Soccer Scoreboard API (no API key required, no aggressive rate limiting).
 * Returns complete daily & live fixtures, scores, team badges, venues, and TV broadcasts.
 */
interface EspnScoreboardApiService {

    @GET("apis/site/v2/sports/soccer/{leagueSlug}/scoreboard")
    suspend fun getLeagueScoreboard(
        @Path("leagueSlug") leagueSlug: String,
        @Query("dates") dates: String? = null
    ): EspnScoreboardResponse
}

data class EspnScoreboardResponse(
    @SerializedName("leagues") val leagues: List<EspnLeagueDto>? = null,
    @SerializedName("events") val events: List<EspnEventDto>? = null
)

data class EspnLeagueDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("abbreviation") val abbreviation: String? = null,
    @SerializedName("slug") val slug: String? = null
)

data class EspnEventDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("shortName") val shortName: String? = null,
    @SerializedName("status") val status: EspnStatusDto? = null,
    @SerializedName("competitions") val competitions: List<EspnCompetitionDto>? = null
)

data class EspnCompetitionDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("venue") val venue: EspnVenueDto? = null,
    @SerializedName("competitors") val competitors: List<EspnCompetitorDto>? = null,
    @SerializedName("broadcasts") val broadcasts: List<EspnBroadcastDto>? = null,
    @SerializedName("geoBroadcasts") val geoBroadcasts: List<EspnGeoBroadcastDto>? = null,
    @SerializedName("status") val status: EspnStatusDto? = null
)

data class EspnVenueDto(
    @SerializedName("fullName") val fullName: String? = null
)

data class EspnCompetitorDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("homeAway") val homeAway: String? = null,
    @SerializedName("score") val score: String? = null,
    @SerializedName("team") val team: EspnTeamDto? = null
)

data class EspnTeamDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("displayName") val displayName: String? = null,
    @SerializedName("shortDisplayName") val shortDisplayName: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("logo") val logo: String? = null
)

data class EspnStatusDto(
    @SerializedName("displayClock") val displayClock: String? = null,
    @SerializedName("period") val period: Int? = null,
    @SerializedName("type") val type: EspnStatusTypeDto? = null
)

data class EspnStatusTypeDto(
    @SerializedName("name") val name: String? = null,
    @SerializedName("state") val state: String? = null,
    @SerializedName("completed") val completed: Boolean? = null,
    @SerializedName("description") val description: String? = null,
    @SerializedName("shortDetail") val shortDetail: String? = null
)

data class EspnBroadcastDto(
    @SerializedName("market") val market: String? = null,
    @SerializedName("names") val names: List<String>? = null
)

data class EspnGeoBroadcastDto(
    @SerializedName("region") val region: String? = null,
    @SerializedName("lang") val lang: String? = null,
    @SerializedName("media") val media: EspnGeoBroadcastMediaDto? = null
)

data class EspnGeoBroadcastMediaDto(
    @SerializedName("shortName") val shortName: String? = null,
    @SerializedName("logo") val logo: String? = null
)
