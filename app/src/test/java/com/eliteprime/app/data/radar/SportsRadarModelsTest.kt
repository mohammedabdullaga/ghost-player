package com.eliteprime.app.data.radar

import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.toSmallSportsDbImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class SportsRadarModelsTest {

    @Test
    fun `formatLocalKickoffTime converts UTC strTimestamp to target timezone`() {
        val match = RadarMatch(
            idEvent = "1",
            idLeague = "4328",
            leagueName = "Premier League",
            homeTeam = "Liverpool",
            awayTeam = "Man City",
            timestampUtc = "2026-04-12T18:30:00+00:00"
        )

        assertEquals("21:30", match.formatLocalKickoffTime(ZoneId.of("Asia/Riyadh")))
        assertEquals("18:30", match.formatLocalKickoffTime(ZoneId.of("UTC")))

        // ESPN ISO format without seconds ("2026-12-02T19:30Z")
        val espnMatch = match.copy(timestampUtc = "2026-12-02T19:30Z")
        assertEquals("22:30", espnMatch.formatLocalKickoffTime(ZoneId.of("Asia/Riyadh")))
        assertEquals("19:30", espnMatch.formatLocalKickoffTime(ZoneId.of("UTC")))
    }

    @Test
    fun `toSmallSportsDbImage appends small suffix once only for TheSportsDB URLs`() {
        val raw = "https://www.thesportsdb.com/images/media/team/badge/abc123.png"
        assertEquals("$raw/small", raw.toSmallSportsDbImage())
        assertEquals("$raw/small", "$raw/small".toSmallSportsDbImage())

        val other = "https://a.espncdn.com/i/teamlogos/soccer/500/364.png"
        assertEquals(other, other.toSmallSportsDbImage())
    }

    @Test
    fun `match status parser classifies live halftime finished and not started`() {
        assertEquals(RadarMatchStatus.NOT_STARTED, RadarMatchStatus.fromRaw("NS"))
        assertEquals(RadarMatchStatus.NOT_STARTED, RadarMatchStatus.fromRaw("Scheduled"))
        assertEquals(RadarMatchStatus.LIVE, RadarMatchStatus.fromRaw("1H"))
        assertEquals(RadarMatchStatus.LIVE, RadarMatchStatus.fromRaw("2H"))
        assertTrue(RadarMatchStatus.fromRaw("67'").isLiveNow)
        assertTrue(RadarMatchStatus.fromRaw("80'").isLiveNow)
        assertEquals(RadarMatchStatus.HALFTIME, RadarMatchStatus.fromRaw("HT"))
        assertTrue(RadarMatchStatus.fromRaw("HT").isLiveNow)
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("FT"))
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("FT-Pens"))
        assertFalse(RadarMatchStatus.fromRaw("FT").isLiveNow)
    }

    @Test
    fun `live score refresh window is 5 minutes between 13-00 GMT and 04-00 GMT and 60 minutes otherwise`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        // Active 5-minute window: 13:00 .. 23:59 GMT and 00:00 .. 03:59 GMT
        for (hour in listOf(13, 15, 19, 23, 0, 1, 3)) {
            assertTrue("Expected hour $hour GMT to be inside live score window", repo.isInLiveScoreWindowUtc(hour))
            val ts = java.time.Instant.parse("2026-12-02T${"%02d".format(hour)}:30:00Z").toEpochMilli()
            assertEquals(repo.LIVE_WINDOW_REFRESH_MS, repo.activeScoreRefreshIntervalMs(ts))
        }
        // Quiet hours: 04:00 .. 12:59 GMT
        for (hour in listOf(4, 5, 8, 12)) {
            assertFalse("Expected hour $hour GMT to be outside live score window", repo.isInLiveScoreWindowUtc(hour))
            val ts = java.time.Instant.parse("2026-12-02T${"%02d".format(hour)}:00:00Z").toEpochMilli()
            assertEquals(repo.OFF_PEAK_REFRESH_MS, repo.activeScoreRefreshIntervalMs(ts))
        }
    }

    @Test
    fun `applyLivescoreOverlay replaces stale eventsday score with real-time v2 livescore and minute`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        val staleMatch = RadarMatch(
            idEvent = "2506397",
            idLeague = "4335",
            leagueName = "Spanish La Liga",
            homeTeam = "Real Sociedad",
            awayTeam = "Real Madrid",
            rawStatus = "1H",
            homeScore = "0",
            awayScore = "0"
        )

        val liveInPlay = com.eliteprime.app.data.remote.TheSportsDbV2LivescoreDto(
            idEvent = "2506397",
            intHomeScore = "0",
            intAwayScore = "4",
            strStatus = "2H",
            strProgress = "74"
        )
        val overlaidLive = repo.applyLivescoreOverlay(staleMatch, liveInPlay)
        assertEquals("0", overlaidLive.homeScore)
        assertEquals("4", overlaidLive.awayScore)
        assertEquals("74'", overlaidLive.rawStatus)
        assertTrue(overlaidLive.status.isLiveNow)

        val liveFinished = liveInPlay.copy(strStatus = "FT", strProgress = "90")
        val overlaidFt = repo.applyLivescoreOverlay(staleMatch, liveFinished)
        assertEquals("0", overlaidFt.homeScore)
        assertEquals("4", overlaidFt.awayScore)
        assertEquals("FT", overlaidFt.rawStatus)
        assertEquals(RadarMatchStatus.FINISHED, overlaidFt.status)
    }

    @Test
    fun `parseGoalTimeline keeps only valid goals sorted by minute and excludes cards and subs`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        val rawEvents = listOf(
            com.eliteprime.app.data.remote.TheSportsDbV2TimelineEventDto(
                strTimeline = "Card",
                strTimelineDetail = "Yellow Card",
                strHome = "Yes",
                strPlayer = "Héctor Fort",
                intTime = "36"
            ),
            com.eliteprime.app.data.remote.TheSportsDbV2TimelineEventDto(
                strTimeline = "Goal",
                strTimelineDetail = "Normal Goal",
                strHome = "No",
                strPlayer = "Vinícius Júnior",
                strAssist = "Arda Güler",
                intTime = "76"
            ),
            com.eliteprime.app.data.remote.TheSportsDbV2TimelineEventDto(
                strTimeline = "Goal",
                strTimelineDetail = "Penalty",
                strHome = "No",
                strPlayer = "Eduardo Camavinga",
                strAssist = "NULL",
                intTime = "51"
            ),
            com.eliteprime.app.data.remote.TheSportsDbV2TimelineEventDto(
                strTimeline = "Goal",
                strTimelineDetail = "Own Goal",
                strHome = "Yes",
                strPlayer = "Defender",
                strAssist = "",
                intTime = "45+2"
            ),
            com.eliteprime.app.data.remote.TheSportsDbV2TimelineEventDto(
                strTimeline = "Goal",
                strTimelineDetail = "Missed Penalty",
                strHome = "Yes",
                strPlayer = "Striker",
                intTime = "60"
            ),
            com.eliteprime.app.data.remote.TheSportsDbV2TimelineEventDto(
                strTimeline = "subst",
                strTimelineDetail = "Substitution 1",
                strHome = "Yes",
                strPlayer = "Pablo Marín",
                intTime = "59"
            )
        )

        val goals = repo.parseGoalTimeline(rawEvents)
        assertEquals(3, goals.size)

        assertEquals("45+2'", goals[0].formattedMinute)
        assertTrue(goals[0].isOwnGoal)
        assertTrue(goals[0].isHome)

        assertEquals("51'", goals[1].formattedMinute)
        assertEquals("Eduardo Camavinga", goals[1].playerName)
        assertEquals("", goals[1].assistName)
        assertTrue(goals[1].isPenalty)
        assertFalse(goals[1].isHome)

        assertEquals("76'", goals[2].formattedMinute)
        assertEquals("Vinícius Júnior", goals[2].playerName)
        assertEquals("Arda Güler", goals[2].assistName)
        assertFalse(goals[2].isPenalty)
        assertFalse(goals[2].isOwnGoal)
    }
}
