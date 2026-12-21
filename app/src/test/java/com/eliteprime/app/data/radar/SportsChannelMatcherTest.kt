package com.eliteprime.app.data.radar

import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.model.ChannelMatchTier
import com.eliteprime.app.data.model.MatchTvBroadcaster
import com.eliteprime.app.data.model.RadarMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsChannelMatcherTest {

    private val matcher = SportsChannelMatcher()

    @Test
    fun `matches exact API broadcasters and sorts Arabic first with zero Tier 2 fallback`() {
        val match = RadarMatch(
            idEvent = "1001",
            idLeague = "4335",
            leagueName = "Spanish La Liga",
            homeTeam = "Real Madrid",
            awayTeam = "Barcelona",
            tvChannels = listOf(
                MatchTvBroadcaster("Premier Sports 2", "UK"),
                MatchTvBroadcaster("beIN Sports 2", "Qatar"),
                MatchTvBroadcaster("ESPN Deportes", "USA")
            )
        )

        val streams = listOf(
            LiveStream(id = 1, name = "UK | Premier Sports 2 FHD"),
            LiveStream(id = 2, name = "AR | BEIN SPORTS 2 HD 4K"),
            LiveStream(id = 3, name = "AR | BEIN SPORTS 5 HD"),
            LiveStream(id = 4, name = "US: ESPN Deportes HD"),
            LiveStream(id = 5, name = "UK | BBC One HD"),
            LiveStream(id = 6, name = "AR | beIN Sports 1 4K")
        )

        val results = matcher.matchChannels(match, streams)

        assertEquals(3, results.size)
        // Arabic beIN Sports 2 must be sorted first
        assertEquals(2L, results[0].stream.id)
        assertTrue(results[0].isArabicChannel)
        assertEquals(ChannelMatchTier.TIER_1_BROADCASTER, results[0].tier)

        // beIN Sports 5 and beIN Sports 1 must NOT match "beIN Sports 2"
        assertFalse(results.any { it.stream.id == 3L || it.stream.id == 6L })
        val foreignIds = results.drop(1).map { it.stream.id }.toSet()
        assertEquals(setOf(1L, 4L), foreignIds)
    }

    @Test
    fun `returns empty when tvChannels is empty or none exist in playlist — zero Tier 2 injection`() {
        val emptyApiMatch = RadarMatch(
            idEvent = "2001",
            idLeague = "4328", // Premier League
            leagueName = "Premier League",
            homeTeam = "Liverpool",
            awayTeam = "Sunderland",
            tvChannels = emptyList()
        )
        val unmatchedApiMatch = RadarMatch(
            idEvent = "2002",
            idLeague = "4668", // Saudi Pro League
            leagueName = "Saudi Pro League",
            homeTeam = "Al Hilal",
            awayTeam = "Al Nassr",
            tvChannels = listOf(MatchTvBroadcaster("Some Rare Channel 99", "JP"))
        )

        val streams = listOf(
            LiveStream(id = 10, name = "KSA | SSC 1 HD"),
            LiveStream(id = 11, name = "AR | Thmanyah Sports 1"),
            LiveStream(id = 12, name = "AR | beIN Sports 1 4K"),
            LiveStream(id = 13, name = "UK | Sky Sports Premier League FHD"),
            LiveStream(id = 14, name = "DE | DAZN 1 FHD")
        )

        assertTrue(matcher.matchChannels(emptyApiMatch, streams).isEmpty())
        assertTrue(matcher.matchChannels(unmatchedApiMatch, streams).isEmpty())
    }

    @Test
    fun `strict brand qualifier and channel number alignment prevents Sky MultiSports Arena false positives`() {
        val match = RadarMatch(
            idEvent = "3001",
            idLeague = "4328",
            leagueName = "Premier League",
            homeTeam = "Arsenal",
            awayTeam = "Chelsea",
            tvChannels = listOf(
                MatchTvBroadcaster("Sky Sport 8 NZ", "New Zealand"),
                MatchTvBroadcaster("Sky Sports Main Event", "United Kingdom"),
                MatchTvBroadcaster("MultiSports 1 FR", "France"),
                MatchTvBroadcaster("Arena Sport 4 SI", "Slovenia"),
                MatchTvBroadcaster("USA Network", "United States")
            )
        )

        val streams = listOf(
            // Exact matches that MUST pass
            LiveStream(id = 1, name = "NZ | Sky Sport 8 FHD"),
            LiveStream(id = 2, name = "UK | Sky Sports Main Events 4K"),
            LiveStream(id = 3, name = "FR | MultiSports 1 HD"),
            LiveStream(id = 4, name = "SI | Arena Sport 4 FHD"),
            LiveStream(id = 5, name = "US | USA Network East FHD"),
            // False positives that MUST be rejected
            LiveStream(id = 10, name = "DE | Sky Sport Bundesliga 8 HD"),
            LiveStream(id = 11, name = "AT | Sky Sport Austria 1 FHD"),
            LiveStream(id = 12, name = "NZ | Sky Sport 4 HD"),
            LiveStream(id = 13, name = "UK | Sky Sports Premier League 4K"),
            LiveStream(id = 14, name = "FR | MultiSports 2 HD"),
            LiveStream(id = 15, name = "SI | Arena Sport 1 FHD"),
            LiveStream(id = 16, name = "DE | Sky Sport 8 HD"),
            LiveStream(id = 17, name = "US | USA Today HD"),
            LiveStream(id = 18, name = "AR: ALGERIE CANAL TV 2")
        )

        val results = matcher.matchChannels(match, streams)
        val matchedIds = results.map { it.stream.id }.toSet()

        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), matchedIds)
    }

    @Test
    fun `DAZN Spain matches only Spanish DAZN 1 and DAZN 2 and never UK or DE DAZN`() {
        val match = RadarMatch(
            idEvent = "3002",
            idLeague = "4335",
            leagueName = "La Liga",
            homeTeam = "Barcelona",
            awayTeam = "Real Madrid",
            tvChannels = listOf(
                MatchTvBroadcaster("DAZN Spain", "Spain")
            )
        )

        val streams = listOf(
            LiveStream(id = 1, name = "ES | DAZN 1 4K HEVC"),
            LiveStream(id = 2, name = "ES | DAZN 1 SD"),
            LiveStream(id = 3, name = "ES | DAZN 2 FHD"),
            LiveStream(id = 4, name = "ES | DAZN 15 HD"),
            LiveStream(id = 5, name = "ES | DAZN F1 FHD"),
            LiveStream(id = 6, name = "DE | DAZN 1 FHD"),
            LiveStream(id = 7, name = "UK | DAZN 1 4K"),
            LiveStream(id = 8, name = "DAZN 1 HD")
        )

        val results = matcher.matchChannels(match, streams)
        val matchedIds = results.map { it.stream.id }.toSet()

        assertEquals(setOf(1L, 3L), matchedIds)
        assertEquals("ES", results[0].countryCode)
    }

    @Test
    fun `normalizes M+ and Movistar sub-channels accurately`() {
        val match = RadarMatch(
            idEvent = "3003",
            idLeague = "4480",
            leagueName = "Champions League",
            homeTeam = "Real Madrid",
            awayTeam = "Bayern Munich",
            tvChannels = listOf(
                MatchTvBroadcaster("M+ Liga de Campeones", "Spain"),
                MatchTvBroadcaster("M+ Vamos 3", "Spain")
            )
        )

        val streams = listOf(
            LiveStream(id = 1, name = "ES | Movistar Liga de Campeones 4K"),
            LiveStream(id = 2, name = "ES | Movistar Vamos 3 FHD"),
            LiveStream(id = 3, name = "ES | Movistar Vamos 1 FHD"),
            LiveStream(id = 4, name = "ES | Movistar LaLiga 4K"),
            LiveStream(id = 5, name = "ES | M+ Liga de Campeones 2 HD")
        )

        val results = matcher.matchChannels(match, streams)
        val matchedIds = results.map { it.stream.id }.toSet()

        assertEquals(setOf(1L, 2L), matchedIds)
    }

    @Test
    fun `hidden locked separator and +6H timeshift duplicates are grouped into quality-ordered dropdown variants`() {
        val match = RadarMatch(
            idEvent = "4004",
            idLeague = "4328",
            leagueName = "Premier League",
            homeTeam = "Liverpool",
            awayTeam = "Arsenal",
            tvChannels = listOf(
                MatchTvBroadcaster("beIN Sports 1", "MENA"),
                MatchTvBroadcaster("beIN Sports 1 HD", "Qatar")
            )
        )

        val streams = listOf(
            LiveStream(id = 1, name = "##### AR SPORTS #####"),
            LiveStream(id = 2, name = "AR | beIN Sports 1 LQ"),
            LiveStream(id = 3, name = "AR | beIN Sports 1 SD"),
            LiveStream(id = 4, name = "AR | beIN Sports 1 HD"),
            LiveStream(id = 5, name = "AR | beIN Sports 1 FHD"),
            LiveStream(id = 6, name = "AR | beIN Sports 1 +6H 4K"),
            LiveStream(id = 7, name = "AR | beIN Sports 1 4K UHD HEVC 50FPS"),
            LiveStream(id = 8, name = "AR | beIN Sports 1 4K", isHidden = true),
            LiveStream(id = 9, name = "AR | beIN Sports 1 4K", isLocked = true),
            LiveStream(id = 10, name = "AR | beIN Sports 1 RAW")
        )

        matcher.warmSportsIndex(streams)
        assertTrue(matcher.isIndexWarm())
        assertEquals(streams.size, matcher.indexedPlaylistSize)

        val results = matcher.matchChannelsUsingWarmIndex(match)!!

        // Collapses all live copies into ONE top-level row with dropdown variants sorted highest quality first
        assertEquals(1, results.size)
        val primary = results[0]
        assertEquals(7L, primary.stream.id)
        assertEquals("4K", primary.qualityLabel)
        assertEquals("beIN Sports 1", primary.displayName)
        assertEquals("AR", primary.countryCode)
        assertTrue(primary.hasMultipleVariants)

        // Live variants ordered 4K -> RAW -> FHD -> HD -> SD/LQ (timeshift +6H, hidden, locked, separator excluded)
        val variantIds = primary.variants.map { it.stream.id }
        assertEquals(listOf(7L, 10L, 5L, 4L, 2L, 3L), variantIds)
        assertEquals(listOf("4K", "RAW", "FHD", "HD", "LQ", "SD"), primary.variants.map { it.qualityLabel })
        assertFalse(variantIds.contains(6L)) // +6H timeshift excluded when live feeds exist
        assertEquals(results, matcher.getCachedMatchResult(match))
    }

    @Test
    fun `single stream channel has no dropdown while multi-feed channel populates variants`() {
        val match = RadarMatch(
            idEvent = "4005",
            idLeague = "4335",
            leagueName = "La Liga",
            homeTeam = "Barcelona",
            awayTeam = "Sevilla",
            tvChannels = listOf(
                MatchTvBroadcaster("DAZN Spain", "Spain")
            )
        )

        val streams = listOf(
            LiveStream(id = 1, name = "ES | DAZN 1 UHD"),
            LiveStream(id = 2, name = "ES | DAZN 1 RAW"),
            LiveStream(id = 3, name = "ES | DAZN 1 FHD"),
            LiveStream(id = 4, name = "ES | DAZN 2 FHD")
        )

        val results = matcher.matchChannels(match, streams)
        assertEquals(2, results.size)

        val dazn1 = results.first { it.displayName.contains("1") }
        val dazn2 = results.first { it.displayName.contains("2") }

        assertTrue(dazn1.hasMultipleVariants)
        assertEquals(listOf("UHD", "RAW", "FHD"), dazn1.variants.map { it.qualityLabel })
        assertEquals(listOf(1L, 2L, 3L), dazn1.variants.map { it.stream.id })

        assertFalse(dazn2.hasMultipleVariants)
        assertTrue(dazn2.variants.isEmpty())
    }

    @Test
    fun `detectArabicChannel distinguishes Arabic beIN from foreign beIN`() {
        assertTrue(matcher.detectArabicChannel("AR | beIN Sports 1 HD"))
        assertTrue(matcher.detectArabicChannel("beIN Sports 2 4K"))
        assertTrue(matcher.detectArabicChannel("SSC 1 Extra HD"))
        assertTrue(matcher.detectArabicChannel("AD Sports Premium 1"))
        assertTrue(matcher.detectArabicChannel("قناة الكأس 1"))

        assertFalse(matcher.detectArabicChannel("FR | beIN Sports 1 HD"))
        assertFalse(matcher.detectArabicChannel("US | beIN Sports EN"))
        assertFalse(matcher.detectArabicChannel("TR: beIN Sports 1"))
        assertFalse(matcher.detectArabicChannel("UK | Sky Sports Premier League"))
        assertFalse(matcher.detectArabicChannel("ES | Movistar LaLiga HD"))
    }

    @Test
    fun `toCachedChannelGroups and hydrateCachedChannelGroups round-trip variants and filter hidden streams`() {
        val match = RadarMatch(
            idEvent = "99001",
            idLeague = "4335",
            leagueName = "La Liga",
            homeTeam = "Barcelona",
            awayTeam = "Atletico Madrid",
            tvChannels = listOf(
                MatchTvBroadcaster("beIN Sports 1", "Qatar", "https://logo/bein.png"),
                MatchTvBroadcaster("DAZN Spain", "Spain", "https://logo/dazn.png")
            )
        )

        val streams = listOf(
            LiveStream(id = 101, name = "AR | beIN Sports 1 FHD"),
            LiveStream(id = 102, name = "AR | beIN Sports 1 4K"),
            LiveStream(id = 201, name = "ES | DAZN 1 HD"),
            LiveStream(id = 202, name = "ES | DAZN 1 UHD")
        )

        val matched = matcher.matchChannels(match, streams)
        val cachedGroups = matcher.toCachedChannelGroups(matched)
        assertEquals(2, cachedGroups.size)

        // Simulate User 2 whose local playlist has stream 102 hidden and only has 101 + 201 + 202
        val user2StreamsById = mapOf(
            101L to LiveStream(id = 101, name = "AR | beIN Sports 1 FHD"),
            102L to LiveStream(id = 102, name = "AR | beIN Sports 1 4K", isHidden = true),
            201L to LiveStream(id = 201, name = "ES | DAZN 1 HD"),
            202L to LiveStream(id = 202, name = "ES | DAZN 1 UHD")
        )

        val freshMatcher = SportsChannelMatcher()
        val hydrated = freshMatcher.hydrateCachedChannelGroups(cachedGroups, user2StreamsById)
        assertEquals(2, hydrated.size)

        // Arabic first; hidden 4K variant filtered out cleanly leaving FHD stream 101
        val arabic = hydrated.first()
        assertTrue(arabic.isArabicChannel)
        assertEquals(101L, arabic.stream.id)
        assertFalse(arabic.hasMultipleVariants)

        // DAZN keeps both variants sorted UHD -> HD
        val dazn = hydrated[1]
        assertEquals(202L, dazn.stream.id)
        assertEquals(listOf(202L, 201L), dazn.variants.map { it.stream.id })

        // Different provider with none of those IDs returns empty so caller falls back to local matching
        assertTrue(freshMatcher.hydrateCachedChannelGroups(cachedGroups, emptyMap()).isEmpty())
    }

    @Test
    fun `matches real provider channels with Unicode superscripts SP-soccer-RTS emoji and server prefixes`() {
        val match = RadarMatch(
            idEvent = "2494152",
            idLeague = "4328",
            leagueName = "English Premier League",
            homeTeam = "Arsenal",
            awayTeam = "Manchester United",
            tvChannels = listOf(
                MatchTvBroadcaster("beIN Sports 1", "Qatar"),
                MatchTvBroadcaster("Sky Sports Main Event", "United Kingdom"),
                MatchTvBroadcaster("TNT Sports 1", "United Kingdom"),
                MatchTvBroadcaster("USA Network", "United States"),
                MatchTvBroadcaster("Sky Sport 8 NZ", "New Zealand"),
                MatchTvBroadcaster("M+ Liga de Campeones", "Spain"),
                MatchTvBroadcaster("Thmanyah 1", "Saudi Arabia"),
                MatchTvBroadcaster("DAZN 1", "Germany")
            )
        )

        val streams = listOf(
            LiveStream(id = 285675, name = "8K: beIN SP⚽RTS 1 SD"),
            LiveStream(id = 285695, name = "8K: beIN SP⚽RTS 1 ᴴᴰ"),
            LiveStream(id = 285712, name = "8K: beIN SP⚽RTS 1 ʰᵉᵛᶜ"),
            LiveStream(id = 285643, name = "8K: beIN SP⚽RTS 1 ᴿᴬᵂ"),
            LiveStream(id = 263901, name = "F: beIN SP⚽RTS 1 SD"),
            LiveStream(id = 263958, name = "BE: beIN SP⚽RTS 1 SD"),
            LiveStream(id = 264016, name = "◉: beIN Sp⚽rts 1 ᴴᴰ"),
            LiveStream(id = 264068, name = "ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ"),
            LiveStream(id = 288045, name = "UK: SKY SPORTS MAIN EVENTS ᴴᴰ"),
            LiveStream(id = 288038, name = "UK: TNT SPORTS 1 ᴴᴰ"),
            LiveStream(id = 630001, name = "UK: TNT SPORTS 1 ᴴᴰ ᵃᵐᶻ"),
            LiveStream(id = 292039, name = "US: USA NETWORK EAST ᴴᴰ"),
            LiveStream(id = 291920, name = "US: USA NETWORK ᴴᴰ"),
            LiveStream(id = 751701, name = "ES: M+ LIGA DE CAMPEONES ᴴᴰ"),
            LiveStream(id = 793897, name = "BE: THMANYAH 1 ⱽᴵᴾ ⁴ᴷ ³⁸⁴⁰ᵖ"),
            LiveStream(id = 322612, name = "8K: THMANYAH 1 ᴿᴬᵂ"),
            LiveStream(id = 287213, name = "DE: DAZN 1 ᴴᴰ (WEB 720P)"),
            // German WOW Sky Sport 8 must NOT false-match Sky Sport 8 NZ
            LiveStream(id = 791876, name = "WOW: SKY SPORT 8 ᴴᴰ"),
            // English beIN Sports 1 must NOT collide with Arabic beIN Sports 1
            LiveStream(id = 288049, name = "UK: BEIN SP⚽RTS 1 ENGLISH ᴴᴰ")
        )

        val results = matcher.matchChannels(match, streams)

        // Arabic channels sorted first: Thmanyah 1 (4K) + beIN SPORTS 1 (RAW)
        val bein = results.firstOrNull { it.displayName.contains("beIN", ignoreCase = true) }
        assertTrue("Expected beIN SPORTS 1 to match SP⚽RTS channels", bein != null)
        assertEquals(285643L, bein!!.stream.id)
        assertEquals("RAW", bein.qualityLabel)
        assertEquals("beIN SPORTS 1", bein.displayName)
        assertTrue(bein.isArabicChannel)
        assertEquals(listOf("RAW", "HEVC", "HD", "HD", "SD", "SD", "SD", "SD"), bein.variants.map { it.qualityLabel })

        val thmanyah = results.firstOrNull { it.displayName.contains("THMANYAH", ignoreCase = true) }
        assertTrue("Expected THMANYAH 1 to match superscript 4K/3840p", thmanyah != null)
        assertEquals(793897L, thmanyah!!.stream.id)
        assertEquals("4K", thmanyah.qualityLabel)
        assertEquals("SA", thmanyah.countryCode)
        assertTrue(thmanyah.isArabicChannel)

        val skyMain = results.firstOrNull { it.stream.id == 288045L }
        assertTrue("Expected UK: SKY SPORTS MAIN EVENTS ᴴᴰ to match", skyMain != null)
        assertEquals("HD", skyMain!!.qualityLabel)
        assertEquals("SKY SPORTS MAIN EVENTS", skyMain.displayName)

        val tnt1 = results.firstOrNull { it.displayName.equals("TNT SPORTS 1", ignoreCase = true) }
        assertTrue("Expected UK: TNT SPORTS 1 ᴴᴰ and ᵃᵐᶻ to match", tnt1 != null)
        assertEquals(2, tnt1!!.variants.size)

        val usa = results.firstOrNull { it.displayName.contains("USA NETWORK", ignoreCase = true) }
        assertTrue("Expected US: USA NETWORK ᴴᴰ to match", usa != null)

        val movistar = results.firstOrNull { it.stream.id == 751701L }
        assertTrue("Expected ES: M+ LIGA DE CAMPEONES ᴴᴰ to match", movistar != null)

        val daznDe = results.firstOrNull { it.stream.id == 287213L }
        assertTrue("Expected DE: DAZN 1 ᴴᴰ (WEB 720P) to match", daznDe != null)

        // German WOW: SKY SPORT 8 must NOT match Sky Sport 8 NZ
        assertFalse(results.any { it.stream.id == 791876L })
        // UK: BEIN SP⚽RTS 1 ENGLISH must NOT match Arabic beIN Sports 1
        assertFalse(results.any { it.stream.id == 288049L })
    }
}
