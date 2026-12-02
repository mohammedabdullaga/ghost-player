package com.eliteprime.app.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface TheSportsDbApiService {

    // ---- API v1 (supports both free test key "123" and full Premium key) ----
    @GET("api/v1/json/{apiKey}/eventsday.php")
    suspend fun getEventsForDay(
        @Path("apiKey") apiKey: String = "123",
        @Query("d") dateUtc: String,
        @Query("s") sport: String = "Soccer"
    ): TheSportsDbEventsResponse

    @GET("api/v1/json/{apiKey}/lookuptv.php")
    suspend fun lookupTvChannels(
        @Path("apiKey") apiKey: String = "123",
        @Query("id") eventId: String
    ): TheSportsDbTvResponse

    // ---- API v2 (requires Premium API key via X-API-KEY header) ----
    @GET("api/v2/json/lookup/event_tv/{eventId}")
    suspend fun lookupEventTvV2(
        @Header("X-API-KEY") apiKey: String,
        @Path("eventId") eventId: String
    ): TheSportsDbV2TvResponse

    @GET("api/v2/json/filter/tv/day/{dateUtc}")
    suspend fun filterTvByDayV2(
        @Header("X-API-KEY") apiKey: String,
        @Path("dateUtc") dateUtc: String
    ): TheSportsDbV2TvResponse

    @GET("api/v2/json/schedule/next/league/{leagueId}")
    suspend fun getNextLeagueScheduleV2(
        @Header("X-API-KEY") apiKey: String,
        @Path("leagueId") leagueId: String
    ): TheSportsDbV2ScheduleResponse

    @GET("api/v2/json/schedule/previous/league/{leagueId}")
    suspend fun getPreviousLeagueScheduleV2(
        @Header("X-API-KEY") apiKey: String,
        @Path("leagueId") leagueId: String
    ): TheSportsDbV2ScheduleResponse

    @GET("api/v2/json/livescore/soccer")
    suspend fun getLiveSoccerScoresV2(
        @Header("X-API-KEY") apiKey: String
    ): TheSportsDbV2LivescoreResponse

    @GET("api/v2/json/lookup/event_timeline/{eventId}")
    suspend fun lookupEventTimelineV2(
        @Header("X-API-KEY") apiKey: String,
        @Path("eventId") eventId: String
    ): TheSportsDbV2TimelineResponse
}

data class TheSportsDbEventsResponse(
    @SerializedName("events") val events: List<TheSportsDbEventDto>? = null
)

data class TheSportsDbV2ScheduleResponse(
    @SerializedName("schedule") val schedule: List<TheSportsDbEventDto>? = null,
    @SerializedName("events") val events: List<TheSportsDbEventDto>? = null
) {
    fun allEvents(): List<TheSportsDbEventDto> = schedule ?: events.orEmpty()
}

data class TheSportsDbEventDto(
    @SerializedName("idEvent") val idEvent: String? = null,
    @SerializedName("idLeague") val idLeague: String? = null,
    @SerializedName("strLeague") val strLeague: String? = null,
    @SerializedName("strLeagueBadge") val strLeagueBadge: String? = null,
    @SerializedName("strEvent") val strEvent: String? = null,
    @SerializedName("strHomeTeam") val strHomeTeam: String? = null,
    @SerializedName("strAwayTeam") val strAwayTeam: String? = null,
    @SerializedName("strHomeTeamBadge") val strHomeTeamBadge: String? = null,
    @SerializedName("strAwayTeamBadge") val strAwayTeamBadge: String? = null,
    @SerializedName("strTimestamp") val strTimestamp: String? = null,
    @SerializedName("dateEvent") val dateEvent: String? = null,
    @SerializedName("strTime") val strTime: String? = null,
    @SerializedName("strStatus") val strStatus: String? = null,
    @SerializedName("intHomeScore") val intHomeScore: String? = null,
    @SerializedName("intAwayScore") val intAwayScore: String? = null,
    @SerializedName("strVenue") val strVenue: String? = null
)

data class TheSportsDbTvResponse(
    @SerializedName("tvevent") val tvEvents: List<TheSportsDbTvEventDto>? = null
)

data class TheSportsDbV2TvResponse(
    @SerializedName("lookup") val lookup: List<TheSportsDbTvEventDto>? = null,
    @SerializedName("filter") val filter: List<TheSportsDbTvEventDto>? = null,
    @SerializedName("tvevent") val tvEvents: List<TheSportsDbTvEventDto>? = null
) {
    fun allTvEvents(): List<TheSportsDbTvEventDto> = lookup ?: filter ?: tvEvents.orEmpty()
}

data class TheSportsDbTvEventDto(
    @SerializedName("idEvent") val idEvent: String? = null,
    @SerializedName("strEvent") val strEvent: String? = null,
    @SerializedName("strSport") val strSport: String? = null,
    @SerializedName("strChannel") val strChannel: String? = null,
    @SerializedName("strCountry") val strCountry: String? = null,
    @SerializedName("strLogo") val strLogo: String? = null
)

data class TheSportsDbV2LivescoreResponse(
    @SerializedName("livescore") val livescore: List<TheSportsDbV2LivescoreDto>? = null
)

data class TheSportsDbV2LivescoreDto(
    @SerializedName("idEvent") val idEvent: String? = null,
    @SerializedName("idLeague") val idLeague: String? = null,
    @SerializedName("strHomeTeam") val strHomeTeam: String? = null,
    @SerializedName("strAwayTeam") val strAwayTeam: String? = null,
    @SerializedName("intHomeScore") val intHomeScore: String? = null,
    @SerializedName("intAwayScore") val intAwayScore: String? = null,
    @SerializedName("strStatus") val strStatus: String? = null,
    @SerializedName("strProgress") val strProgress: String? = null
)

data class TheSportsDbV2TimelineResponse(
    @SerializedName("lookup") val lookup: List<TheSportsDbV2TimelineEventDto>? = null,
    @SerializedName("timeline") val timeline: List<TheSportsDbV2TimelineEventDto>? = null
) {
    fun allTimelineEvents(): List<TheSportsDbV2TimelineEventDto> = lookup ?: timeline.orEmpty()
}

data class TheSportsDbV2TimelineEventDto(
    @SerializedName("idTimeline") val idTimeline: String? = null,
    @SerializedName("idEvent") val idEvent: String? = null,
    @SerializedName("strTimeline") val strTimeline: String? = null,
    @SerializedName("strTimelineDetail") val strTimelineDetail: String? = null,
    @SerializedName("strHome") val strHome: String? = null,
    @SerializedName("strPlayer") val strPlayer: String? = null,
    @SerializedName("strAssist") val strAssist: String? = null,
    @SerializedName("strCutout") val strCutout: String? = null,
    @SerializedName("intTime") val intTime: String? = null,
    @SerializedName("strTeam") val strTeam: String? = null
)
