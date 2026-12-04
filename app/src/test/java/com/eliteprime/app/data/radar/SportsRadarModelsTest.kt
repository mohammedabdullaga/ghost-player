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

    @Test
    fun `finished match never regresses to live and pickMoreProgressedEvent prefers FT over stale 1H`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        val finishedMatch = RadarMatch(
            idEvent = "2506397",
            idLeague = "4335",
            leagueName = "Spanish La Liga",
            homeTeam = "Real Sociedad",
            awayTeam = "Real Madrid",
            rawStatus = "FT",
            homeScore = "0",
            awayScore = "4"
        )
        val staleLive = com.eliteprime.app.data.remote.TheSportsDbV2LivescoreDto(
            idEvent = "2506397",
            intHomeScore = "0",
            intAwayScore = "0",
            strStatus = "1H",
            strProgress = "15"
        )
        val guarded = repo.applyLivescoreOverlay(finishedMatch, staleLive)
        assertEquals(RadarMatchStatus.FINISHED, guarded.status)
        assertEquals("FT", guarded.rawStatus)
        assertEquals("0", guarded.homeScore)
        assertEquals("4", guarded.awayScore)

        val dtoStale = com.eliteprime.app.data.remote.TheSportsDbEventDto(
            idEvent = "2506397",
            strStatus = "1H",
            intHomeScore = "0",
            intAwayScore = "0"
        )
        val dtoFinished = com.eliteprime.app.data.remote.TheSportsDbEventDto(
            idEvent = "2506397",
            strStatus = "FT",
            intHomeScore = "0",
            intAwayScore = "4"
        )
        assertEquals("FT", repo.pickMoreProgressedEvent(dtoStale, dtoFinished).strStatus)
        assertEquals("FT", repo.pickMoreProgressedEvent(dtoFinished, dtoStale).strStatus)
        assertEquals(RadarMatchStatus.HALFTIME, RadarMatchStatus.fromRaw("BT"))
        assertTrue(RadarMatchStatus.fromRaw("BT").isLiveNow)
    }

    @Test
    fun `Nova Sport 4 CZ matches Czech and Slovak feeds but rejects Greek Nova Sports`() {
        val matcher = SportsChannelMatcher()
        val match = RadarMatch(
            idEvent = "2506389",
            idLeague = "4335",
            leagueName = "Spanish La Liga",
            homeTeam = "Barcelona",
            awayTeam = "Atlético Madrid",
            tvChannels = listOf(
                com.eliteprime.app.data.model.MatchTvBroadcaster(
                    channelName = "Nova Sport 4 CZ",
                    country = "Czechia"
                )
            )
        )
        val streams = listOf(
            com.eliteprime.app.data.local.entity.LiveStream(id = 1L, name = "SK | Nova Sport 4 FHD"),
            com.eliteprime.app.data.local.entity.LiveStream(id = 2L, name = "CZ/SK | Nova Sport 4 HD"),
            com.eliteprime.app.data.local.entity.LiveStream(id = 3L, name = "GR | Nova Sports 4 HD")
        )
        val matched = matcher.matchChannels(match, streams)
        assertEquals(1, matched.size)
        val allMatchedIds = (listOf(matched.first()) + matched.first().variants).map { it.stream.id }.toSet()
        assertTrue(1L in allMatchedIds || 2L in allMatchedIds)
        assertFalse(3L in allMatchedIds)
    }

    @Test
    fun `TopEuropeanClubs recognizes top 5 clubs across top 5 leagues and rejects others`() {
        val top = com.eliteprime.app.data.model.TopEuropeanClubs

        val expectedTopClubs = listOf(
            // England
            "Manchester City", "Man City", "Arsenal FC", "Liverpool", "Chelsea", "Man Utd", "Manchester United",
            // Spain
            "Real Madrid CF", "FC Barcelona", "Atlético Madrid", "Athletic Club", "Villarreal CF",
            // Italy
            "Inter", "Inter Milan", "AC Milan", "Juventus", "SSC Napoli", "AS Roma",
            // Germany
            "FC Bayern München", "Borussia Dortmund", "Bayer 04 Leverkusen", "RB Leipzig", "Eintracht Frankfurt",
            // France
            "Paris Saint-Germain", "Paris SG", "Olympique de Marseille", "AS Monaco", "Olympique Lyonnais", "LOSC Lille"
        )
        for (club in expectedTopClubs) {
            assertTrue("Expected '$club' to be recognized as a top European club", top.isTopClub(club))
        }

        val nonTopClubs = listOf(
            "Getafe", "Osasuna", "Nottingham Forest", "Brentford", "Internacional",
            "Arsenal Women", "Chelsea U21", "Barcelona B", "Al Hilal"
        )
        for (club in nonTopClubs) {
            assertFalse("Expected '$club' NOT to match top European clubs", top.isTopClub(club))
        }
    }

    @Test
    fun `TopEuropeanClubs filterHomeMatches keeps today and tomorrow sorted live then upcoming then finished capped at 20`() {
        val top = com.eliteprime.app.data.model.TopEuropeanClubs
        val utc = ZoneId.of("UTC")
        val today = java.time.LocalDate.of(2026, 4, 12)

        val finishedToday = RadarMatch(
            idEvent = "ft1", idLeague = "4335", leagueName = "La Liga",
            homeTeam = "Real Madrid", awayTeam = "Getafe",
            timestampUtc = "2026-04-12T12:00:00Z", rawStatus = "FT", homeScore = "3", awayScore = "0"
        )
        val liveNow = RadarMatch(
            idEvent = "live1", idLeague = "4328", leagueName = "Premier League",
            homeTeam = "Arsenal", awayTeam = "Liverpool",
            timestampUtc = "2026-04-12T15:00:00Z", rawStatus = "62'", homeScore = "1", awayScore = "1"
        )
        val upcomingToday = RadarMatch(
            idEvent = "up1", idLeague = "4332", leagueName = "Serie A",
            homeTeam = "Inter Milan", awayTeam = "Bologna",
            timestampUtc = "2026-04-12T19:45:00Z", rawStatus = "NS"
        )
        val upcomingTomorrow = RadarMatch(
            idEvent = "up2", idLeague = "4331", leagueName = "Bundesliga",
            homeTeam = "Bayern Munich", awayTeam = "Mainz",
            timestampUtc = "2026-04-13T18:30:00Z", rawStatus = "NS"
        )
        val nonTopTeamMatch = RadarMatch(
            idEvent = "other1", idLeague = "4328", leagueName = "Premier League",
            homeTeam = "Brentford", awayTeam = "Wolves",
            timestampUtc = "2026-04-12T16:00:00Z", rawStatus = "NS"
        )
        val dayAfterTomorrow = RadarMatch(
            idEvent = "future1", idLeague = "4334", leagueName = "Ligue 1",
            homeTeam = "Paris SG", awayTeam = "Nantes",
            timestampUtc = "2026-04-14T19:00:00Z", rawStatus = "NS"
        )

        val result = top.filterHomeMatches(
            matches = listOf(finishedToday, upcomingTomorrow, nonTopTeamMatch, dayAfterTomorrow, upcomingToday, liveNow),
            limit = 20,
            zoneId = utc,
            todayLocal = today
        )

        assertEquals(listOf("live1", "up1", "up2", "ft1"), result.map { it.idEvent })

        // Verify cap at 20 when > 20 top-club matches exist
        val manyMatches = (1..25).map { idx ->
            RadarMatch(
                idEvent = "m$idx", idLeague = "4480", leagueName = "Champions League",
                homeTeam = "Barcelona", awayTeam = "Opponent $idx",
                timestampUtc = "2026-04-12T${"%02d".format(idx % 24)}:00:00Z", rawStatus = "NS"
            )
        }
        assertEquals(20, top.filterHomeMatches(manyMatches, limit = 20, zoneId = utc, todayLocal = today).size)
    }

    @Test
    fun `TopEuropeanClubs filterHomeMatches keeps UTC active matchday and live matches past local midnight`() {
        val top = com.eliteprime.app.data.model.TopEuropeanClubs
        val riyadh = ZoneId.of("Asia/Riyadh") // UTC+3
        val todayLocal = java.time.LocalDate.of(2026, 12, 3) // 01:17 AM local
        val todayUtc = java.time.LocalDate.of(2026, 12, 2)   // 22:17 UTC

        val livePastMidnight = RadarMatch(
            idEvent = "barca_atleti", idLeague = "4335", leagueName = "La Liga",
            homeTeam = "Barcelona", awayTeam = "Atlético Madrid",
            timestampUtc = "2026-12-02T20:30:00Z", dateEvent = "2026-12-02",
            rawStatus = "86'", homeScore = "2", awayScore = "1"
        )
        val finishedSameUtcEvening = RadarMatch(
            idEvent = "rm_sociedad", idLeague = "4335", leagueName = "La Liga",
            homeTeam = "Real Sociedad", awayTeam = "Real Madrid",
            timestampUtc = "2026-12-02T18:00:00Z", dateEvent = "2026-12-02",
            rawStatus = "FT", homeScore = "1", awayScore = "2"
        )
        val upcomingNextDay = RadarMatch(
            idEvent = "juve_sassuolo", idLeague = "4332", leagueName = "Coppa Italia",
            homeTeam = "Juventus", awayTeam = "Sassuolo",
            timestampUtc = "2026-12-03T20:00:00Z", dateEvent = "2026-12-03",
            rawStatus = "NS"
        )
        val twoDaysAgo = RadarMatch(
            idEvent = "old_match", idLeague = "4328", leagueName = "Premier League",
            homeTeam = "Arsenal", awayTeam = "Chelsea",
            timestampUtc = "2026-12-01T19:00:00Z", dateEvent = "2026-12-01",
            rawStatus = "FT"
        )

        val result = top.filterHomeMatches(
            matches = listOf(finishedSameUtcEvening, upcomingNextDay, livePastMidnight, twoDaysAgo),
            limit = 20,
            zoneId = riyadh,
            todayLocal = todayLocal,
            todayUtc = todayUtc
        )

        assertEquals(
            listOf("barca_atleti", "juve_sassuolo", "rm_sociedad"),
            result.map { it.idEvent }
        )
    }
}
