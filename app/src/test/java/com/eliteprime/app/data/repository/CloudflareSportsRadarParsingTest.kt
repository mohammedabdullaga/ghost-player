package com.eliteprime.app.data.repository

import com.eliteprime.app.data.model.RadarMatchStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudflareSportsRadarParsingTest {

    @Test
    fun `parseCloudflareRadarPayload decodes 2-day Worker JSON with cups, live clock, and broadcaster hints`() {
        val workerJson = """
            {
              "date": "2026-04-10",
              "days": 2,
              "dates": ["2026-04-10", "2026-04-11"],
              "timezone": "Asia/Bahrain",
              "provider": "api_football_v3",
              "match_count": 2,
              "updated_at": "2026-04-10T18:15:00.000Z",
              "matches": [
                {
                  "idEvent": "af_9001",
                  "apiFootballFixtureId": 9001,
                  "idLeague": "4482",
                  "apiFootballLeagueId": 45,
                  "strLeague": "English FA Cup",
                  "leagueNameAr": "كأس الاتحاد الإنجليزي",
                  "strLeagueBadge": "https://media.api-sports.io/football/leagues/45.png",
                  "leagueRound": "Semi-finals",
                  "leaguePriority": 26,
                  "isCup": true,
                  "strHomeTeam": "Arsenal",
                  "strAwayTeam": "Chelsea",
                  "strHomeTeamBadge": "https://media.api-sports.io/football/teams/42.png",
                  "strAwayTeamBadge": "https://media.api-sports.io/football/teams/49.png",
                  "strTimestamp": "2026-04-10T17:30:00Z",
                  "dateEvent": "2026-04-10",
                  "strTime": "17:30:00",
                  "statusShort": "1H",
                  "elapsedMinute": 38,
                  "extraMinute": null,
                  "strStatus": "38'",
                  "intHomeScore": "1",
                  "intAwayScore": "0",
                  "strVenue": "Wembley Stadium",
                  "tvChannels": [
                    { "strChannel": "beIN Sports", "strCountry": "", "strLogo": "" },
                    { "strChannel": "TNT Sports", "strCountry": "", "strLogo": "" }
                  ]
                },
                {
                  "idEvent": "af_9002",
                  "apiFootballFixtureId": 9002,
                  "idLeague": "4335",
                  "apiFootballLeagueId": 140,
                  "strLeague": "La Liga",
                  "leagueNameAr": "الدوري الإسباني",
                  "leaguePriority": 21,
                  "isCup": false,
                  "strHomeTeam": "Real Madrid",
                  "strAwayTeam": "Barcelona",
                  "strTimestamp": "2026-04-11T19:00:00Z",
                  "dateEvent": "2026-04-11",
                  "strTime": "19:00:00",
                  "statusShort": "NS",
                  "strStatus": "NS",
                  "intHomeScore": "",
                  "intAwayScore": "",
                  "tvChannels": [
                    { "strChannel": "beIN Sports", "strCountry": "", "strLogo": "" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val (matches, updatedAtMs) = SportsRadarRepository.parseCloudflareRadarPayload(workerJson)
        assertEquals(2, matches.size)
        assertTrue(updatedAtMs > 0L)

        val cupMatch = matches[0]
        assertEquals("af_9001", cupMatch.idEvent)
        assertEquals("4482", cupMatch.idLeague)
        assertTrue(cupMatch.isCup)
        assertEquals(RadarMatchStatus.LIVE, cupMatch.status)
        assertEquals("1", cupMatch.homeScore)
        assertEquals("0", cupMatch.awayScore)
        assertEquals(listOf("beIN Sports", "TNT Sports"), cupMatch.tvChannels.map { it.channelName })

        val ligaMatch = matches[1]
        assertEquals("Real Madrid", ligaMatch.homeTeam)
        assertEquals(RadarMatchStatus.NOT_STARTED, ligaMatch.status)
    }
}
