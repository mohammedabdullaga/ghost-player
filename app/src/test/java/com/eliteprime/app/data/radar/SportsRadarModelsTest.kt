package com.eliteprime.app.data.radar

import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.data.model.toSmallSportsDbImage
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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
    fun `match status parser classifies API-Football v3 statuses accurately`() {
        assertEquals(RadarMatchStatus.NOT_STARTED, RadarMatchStatus.fromRaw("NS"))
        assertEquals(RadarMatchStatus.NOT_STARTED, RadarMatchStatus.fromRaw("TBD"))
        assertEquals(RadarMatchStatus.NOT_STARTED, RadarMatchStatus.fromRaw("Scheduled"))
        assertEquals(RadarMatchStatus.LIVE, RadarMatchStatus.fromRaw("1H"))
        assertEquals(RadarMatchStatus.LIVE, RadarMatchStatus.fromRaw("2H"))
        assertEquals(RadarMatchStatus.LIVE, RadarMatchStatus.fromRaw("ET"))
        assertEquals(RadarMatchStatus.LIVE, RadarMatchStatus.fromRaw("P"))
        assertEquals(RadarMatchStatus.LIVE, RadarMatchStatus.fromRaw("INT"))
        assertTrue(RadarMatchStatus.fromRaw("67'").isLiveNow)
        assertTrue(RadarMatchStatus.fromRaw("45+2'").isLiveNow)
        assertTrue(RadarMatchStatus.fromRaw("90+4'").isLiveNow)
        assertEquals(RadarMatchStatus.HALFTIME, RadarMatchStatus.fromRaw("HT"))
        assertEquals(RadarMatchStatus.HALFTIME, RadarMatchStatus.fromRaw("BT"))
        assertTrue(RadarMatchStatus.fromRaw("HT").isLiveNow)
        assertTrue(RadarMatchStatus.fromRaw("BT").isLiveNow)
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("FT"))
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("AET"))
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("PEN"))
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("FT-Pens"))
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("AWD"))
        assertEquals(RadarMatchStatus.FINISHED, RadarMatchStatus.fromRaw("WO"))
        assertFalse(RadarMatchStatus.fromRaw("FT").isLiveNow)
        assertEquals(RadarMatchStatus.POSTPONED, RadarMatchStatus.fromRaw("PST"))
        assertEquals(RadarMatchStatus.POSTPONED, RadarMatchStatus.fromRaw("CANC"))
        assertEquals(RadarMatchStatus.POSTPONED, RadarMatchStatus.fromRaw("ABD"))
    }

    @Test
    fun `WhitelistedLeague maps all 15 API-Football v3 league IDs cleanly`() {
        assertEquals(15, WhitelistedLeague.ALL_API_FOOTBALL_IDS.size)
        assertEquals(WhitelistedLeague.PREMIER_LEAGUE, WhitelistedLeague.fromApiFootballId(39))
        assertEquals(WhitelistedLeague.LA_LIGA, WhitelistedLeague.fromApiFootballId(140))
        assertEquals(WhitelistedLeague.SERIE_A, WhitelistedLeague.fromApiFootballId(135))
        assertEquals(WhitelistedLeague.BUNDESLIGA, WhitelistedLeague.fromApiFootballId(78))
        assertEquals(WhitelistedLeague.LIGUE_1, WhitelistedLeague.fromApiFootballId(61))
        assertEquals(WhitelistedLeague.UEFA_CHAMPIONS_LEAGUE, WhitelistedLeague.fromApiFootballId(2))
        assertEquals(WhitelistedLeague.UEFA_EUROPA_LEAGUE, WhitelistedLeague.fromApiFootballId(3))
        assertEquals(WhitelistedLeague.AFC_CHAMPIONS_LEAGUE_ELITE, WhitelistedLeague.fromApiFootballId(17))
        assertEquals(WhitelistedLeague.FA_CUP, WhitelistedLeague.fromApiFootballId(45))
        assertEquals(WhitelistedLeague.EFL_CARABAO_CUP, WhitelistedLeague.fromApiFootballId(48))
        assertEquals(WhitelistedLeague.COPA_DEL_REY, WhitelistedLeague.fromApiFootballId(143))
        assertEquals(WhitelistedLeague.COPPA_ITALIA, WhitelistedLeague.fromApiFootballId(137))
        assertEquals(WhitelistedLeague.DFB_POKAL, WhitelistedLeague.fromApiFootballId(81))
        assertEquals(WhitelistedLeague.COUPE_DE_FRANCE, WhitelistedLeague.fromApiFootballId(66))
        assertEquals(WhitelistedLeague.SAUDI_KING_CUP, WhitelistedLeague.fromApiFootballId(504))
        assertEquals(null, WhitelistedLeague.fromApiFootballId(99999))
    }

    @Test
    fun `live score refresh window is 15 minutes between 13-00 GMT and 04-00 GMT and 60 minutes otherwise`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        assertEquals(15L * 60L * 1000L, repo.LIVE_WINDOW_REFRESH_MS)
        // Active 15-minute window: 13:00 .. 23:59 GMT and 00:00 .. 03:59 GMT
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
    fun `parseFirestoreMatch maps API-Football v3 document fields broadcasters and sorted goals`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        val firestoreDoc = mapOf(
            "idEvent" to "af_1657653",
            "apiFootballFixtureId" to 1657653L,
            "apiFootballLeagueId" to 39L,
            "idLeague" to "", // verifies fallback resolution via apiFootballLeagueId
            "strLeague" to "Premier League",
            "strLeagueBadge" to "https://media.api-sports.io/football/leagues/39.png",
            "leagueRound" to "Regular Season - 18",
            "strHomeTeam" to "Arsenal",
            "strAwayTeam" to "Chelsea",
            "strHomeTeamBadge" to "https://media.api-sports.io/football/teams/42.png",
            "strAwayTeamBadge" to "https://media.api-sports.io/football/teams/49.png",
            "strTimestamp" to "2026-12-23T19:45:00+00:00",
            "dateEvent" to "2026-12-23",
            "strTime" to "19:45:00",
            "strStatus" to "",
            "statusShort" to "2H",
            "elapsedMinute" to 45L,
            "extraMinute" to 2L,
            "intHomeScore" to "2",
            "intAwayScore" to "1",
            "strVenue" to "Emirates Stadium",
            "tvChannels" to listOf(
                mapOf("strChannel" to "USA Network", "strCountry" to "US", "strLogo" to "")
            ),
            "goals" to listOf(
                mapOf("playerName" to "Saka", "assistName" to "Odegaard", "minute" to "76", "detail" to "Normal Goal", "isHome" to true),
                mapOf("playerName" to "Palmer", "assistName" to "", "minute" to "45+2", "detail" to "Penalty", "isHome" to false)
            )
        )

        val match = repo.parseFirestoreMatch(firestoreDoc)!!
        assertEquals("af_1657653", match.idEvent)
        assertEquals("4328", match.idLeague)
        assertEquals(1657653, match.apiFootballFixtureId)
        assertEquals(39, match.apiFootballLeagueId)
        assertEquals("45+2'", match.rawStatus)
        assertTrue(match.status.isLiveNow)
        assertEquals("2", match.homeScore)
        assertEquals("1", match.awayScore)
        assertEquals(1, match.tvChannels.size)
        assertEquals("USA Network", match.tvChannels.first().channelName)
        assertEquals(2, match.goals.size)
        assertEquals("45+2'", match.goals[0].formattedMinute)
        assertTrue(match.goals[0].isPenalty)
        assertEquals("76'", match.goals[1].formattedMinute)
        assertEquals("Saka", match.goals[1].playerName)
    }

    @Test
    fun `SingleFlightCoalescer deduplicates concurrent calls into one execution`() = runBlocking {
        val executions = java.util.concurrent.atomic.AtomicInteger(0)
        val coalescer = com.eliteprime.app.data.repository.SportsRadarRepository.SingleFlightCoalescer<String>(this)

        val results = coroutineScope {
            (1..8).map {
                async {
                    coalescer.run {
                        executions.incrementAndGet()
                        delay(50)
                        "payload-1"
                    }
                }
            }.awaitAll()
        }

        assertEquals(1, executions.get())
        assertTrue(results.all { it == "payload-1" })

        // Subsequent call after completion starts a fresh execution
        val second = coalescer.run {
            executions.incrementAndGet()
            "payload-2"
        }
        assertEquals(2, executions.get())
        assertEquals("payload-2", second)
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

    @Test
    fun `espnSupportedLeagues excludes unsupported ksa kings cup slug while keeping major leagues`() {
        val supported = com.eliteprime.app.data.repository.SportsRadarRepository.espnSupportedLeagues()
        assertFalse(supported.any { it.espnSlug == "ksa.kings_cup" })
        assertTrue(supported.any { it.espnSlug == "eng.1" })
        assertTrue(supported.any { it.espnSlug == "uefa.champions" })
        assertTrue(supported.any { it.espnSlug == "afc.champions" })
    }

    @Test
    fun `isWithinUpcomingWindow keeps today through plus 7 days and rejects past or far future dates`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        val today = java.time.LocalDate.of(2026, 12, 23)

        assertTrue(repo.isWithinUpcomingWindow("2026-12-23", today))
        assertTrue(repo.isWithinUpcomingWindow("2026-12-26", today))
        assertTrue(repo.isWithinUpcomingWindow("2026-12-30", today))
        assertFalse(repo.isWithinUpcomingWindow("2026-12-22", today))
        assertFalse(repo.isWithinUpcomingWindow("2026-12-09", today))
        assertFalse(repo.isWithinUpcomingWindow("2027-01-02", today))
        assertFalse(repo.isWithinUpcomingWindow("", today))
    }

    @Test
    fun `dynamic non-enum famous leagues parse from Firestore and populate RadarUiState chips and groups by priority`() {
        val repo = com.eliteprime.app.data.repository.SportsRadarRepository
        val afcon = repo.parseFirestoreMatch(
            mapOf(
                "idEvent" to "af_5001",
                "apiFootballFixtureId" to 5001L,
                "apiFootballLeagueId" to 6L,
                "idLeague" to "af_league_6",
                "strLeague" to "Africa Cup of Nations",
                "leagueNameAr" to "كأس أمم أفريقيا",
                "leaguePriority" to 4L,
                "isCup" to true,
                "strHomeTeam" to "Morocco",
                "strAwayTeam" to "Egypt",
                "strTimestamp" to "2026-12-23T19:00:00+00:00",
                "dateEvent" to "2026-12-23",
                "strStatus" to "NS"
            )
        )!!
        val saudiLive = repo.parseFirestoreMatch(
            mapOf(
                "idEvent" to "af_5002",
                "apiFootballFixtureId" to 5002L,
                "apiFootballLeagueId" to 307L,
                "idLeague" to "af_league_307",
                "strLeague" to "Saudi Pro League",
                "leagueNameAr" to "دوري روشن السعودي",
                "leaguePriority" to 25L,
                "isCup" to false,
                "strHomeTeam" to "Al Hilal",
                "strAwayTeam" to "Al Nassr",
                "strTimestamp" to "2026-12-23T18:00:00+00:00",
                "dateEvent" to "2026-12-23",
                "strStatus" to "58'",
                "intHomeScore" to "1",
                "intAwayScore" to "1"
            )
        )!!
        val premierLeague = repo.parseFirestoreMatch(
            mapOf(
                "idEvent" to "af_5003",
                "apiFootballFixtureId" to 5003L,
                "apiFootballLeagueId" to 39L,
                "idLeague" to "4328",
                "strLeague" to "Premier League",
                "leagueNameAr" to "الدوري الإنجليزي",
                "leaguePriority" to 20L,
                "isCup" to false,
                "strHomeTeam" to "Arsenal",
                "strAwayTeam" to "Chelsea",
                "strTimestamp" to "2026-12-23T20:00:00+00:00",
                "dateEvent" to "2026-12-23",
                "strStatus" to "NS"
            )
        )!!

        val uiState = com.eliteprime.app.ui.screens.radar.RadarUiState(
            isLoadingMatches = false,
            matches = listOf(premierLeague, afcon, saudiLive)
        )

        // Live league (Saudi Pro League) floats first, then AFCON (priority 4), then Premier League (priority 20)
        assertEquals(
            listOf("af_league_307", "af_league_6", "4328"),
            uiState.availableLeagueChips.map { it.id }
        )
        assertEquals("دوري روشن السعودي", uiState.availableLeagueChips[0].displayTitle(isArabicLocale = true))
        assertEquals("Africa Cup of Nations", uiState.availableLeagueChips[1].displayTitle(isArabicLocale = false))
        assertEquals("كأس أمم أفريقيا", uiState.groupedMatches[1].displayTitle(isArabicLocale = true))
        assertTrue(uiState.groupedMatches[1].isCup)
    }
}
