package com.eliteprime.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SportsRadarModelsTest {

    @Test
    fun `whitelisted competitions contain all 8 major leagues and 7 domestic cups without Saudi Pro League`() {
        assertEquals(15, WhitelistedLeague.entries.size)

        val expectedLeagueIds = setOf("4328", "4335", "4332", "4331", "4334", "4480", "4481", "4804")
        val expectedCupIds = setOf("4482", "4570", "4483", "4506", "4484", "4485", "4898")

        assertEquals(expectedLeagueIds + expectedCupIds, WhitelistedLeague.ALL_IDS)
        assertEquals(null, WhitelistedLeague.fromId("4668"))
        assertEquals(7, WhitelistedLeague.entries.count { it.isCup })
        assertEquals(8, WhitelistedLeague.entries.count { !it.isCup })

        for (id in expectedCupIds) {
            val cup = WhitelistedLeague.fromId(id)
            assertTrue("Expected cup for id $id", cup != null && cup.isCup)
            assertTrue("Expected non-empty networks for $id", cup!!.officialNetworks.isNotEmpty())
        }
    }

    @Test
    fun `matchDayRelation classifies today tomorrow and other dates correctly`() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 2)

        val todayMatch = RadarMatch(
            idEvent = "1",
            idLeague = "4328",
            leagueName = "Premier League",
            homeTeam = "Arsenal",
            awayTeam = "Chelsea",
            timestampUtc = "2026-12-02T20:00:00Z",
            dateEvent = "2026-12-02"
        )
        val tomorrowMatch = RadarMatch(
            idEvent = "2",
            idLeague = "4482",
            leagueName = "English FA Cup",
            homeTeam = "Liverpool",
            awayTeam = "Man City",
            timestampUtc = "2026-12-03T19:30Z",
            dateEvent = "2026-12-03"
        )
        val laterMatch = RadarMatch(
            idEvent = "3",
            idLeague = "4483",
            leagueName = "Copa del Rey",
            homeTeam = "Real Madrid",
            awayTeam = "Sevilla",
            timestampUtc = "2026-12-05T21:00:00Z",
            dateEvent = "2026-12-05"
        )

        assertEquals(MatchDayRelation.TODAY, todayMatch.matchDayRelation(zone, today))
        assertEquals(MatchDayRelation.TOMORROW, tomorrowMatch.matchDayRelation(zone, today))
        assertEquals(MatchDayRelation.OTHER, laterMatch.matchDayRelation(zone, today))
    }
}
