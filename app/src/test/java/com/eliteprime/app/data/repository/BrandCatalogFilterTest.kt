package com.eliteprime.app.data.repository

import com.eliteprime.app.data.model.BeinShelfCurator
import com.eliteprime.app.data.model.BeinShelfTab
import com.eliteprime.app.data.model.BrandCatalogMatcher
import com.eliteprime.app.data.model.BrandCatalogRegistry
import com.eliteprime.app.data.model.BrandChannelFilterEngine
import com.eliteprime.app.data.model.BrandChannelGroupingEngine
import com.eliteprime.app.data.model.BrandChannelListEntry
import com.eliteprime.app.data.model.BrandChannelQualityParser
import com.eliteprime.app.data.model.BrandQualityFilter
import com.eliteprime.app.data.model.BrandQualityPriority
import com.eliteprime.app.data.model.BrandResolvedChannel
import com.eliteprime.app.data.model.StreamQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandCatalogFilterTest {

    @Test
    fun homeShelf_contains23BrandsPlusExploreAll_andExcludesOther() {
        val homeShelf = BrandCatalogRegistry.HOME_SHELF_BRANDS
        assertEquals(24, homeShelf.size)
        assertTrue(homeShelf.last().isExploreAll)
        assertEquals(BrandCatalogRegistry.KEY_EXPLORE_ALL, homeShelf.last().key)
        assertFalse(homeShelf.any { it.key == BrandCatalogRegistry.KEY_OTHER })

        val expectedKeys = listOf(
            "bein", "tod", "mbc_shahid", "stc", "osn", "thmanyah", "starz_play", "noorplay", "spacetoon",
            "canal_plus", "sky", "dazn", "dstv", "eurosport", "tsn", "tennis", "azam",
            "ligue1", "sky_cinema", "f1", "exxen", "tnt", "tabii",
            "explore_all"
        )
        assertEquals(expectedKeys, homeShelf.map { it.key })

        // `other` must be reachable inside the full directory
        assertTrue(BrandCatalogRegistry.ALL_DIRECTORY_BRANDS.any { it.key == BrandCatalogRegistry.KEY_OTHER })
    }

    @Test
    fun unicodeQualityParser_mapsProviderUnicodeTagsMultiTagsAndSanitizesDisplayName() {
        // RAW / ᴿᴬᵂ
        val rawFeed = BrandChannelQualityParser.parse("AR: beIN Sp⚽rts 1 ᴿᴬᵂ", "bein")
        assertEquals(setOf(StreamQuality.RAW), rawFeed.feedTags)
        assertEquals(StreamQuality.RAW, rawFeed.primaryQuality)
        assertFalse(rawFeed.isUnverifiedEightKTag)
        assertFalse(rawFeed.conflict)
        assertFalse(rawFeed.displayName.contains("⚽"))
        assertTrue(rawFeed.displayName.contains("beIN Sports 1"))

        // Multi-tag UHD + RAW
        val uhdRaw = BrandChannelQualityParser.parse("ᵁᴴᴰ: beIN Sp⚽rts 1 ᴿᴬᵂ", "bein")
        assertEquals(setOf(StreamQuality.RAW, StreamQuality.UHD), uhdRaw.feedTags)
        assertFalse(uhdRaw.conflict)
        assertFalse(uhdRaw.isUnverifiedEightKTag)

        // 4K superscript -> UHD
        val fourK = BrandChannelQualityParser.parse("AR: beIN Sports 1 ⁴ᴷ", "bein")
        assertEquals(setOf(StreamQuality.UHD), fourK.feedTags)
        assertFalse(fourK.isUnverifiedEightKTag)

        // 8K / ⁸ᴷ -> UHD + isUnverifiedEightKTag = true
        val eightK = BrandChannelQualityParser.parse("⁸ᴷ: beIN Sp⚽rts 1 ᴿᴬᵂ", "bein")
        assertTrue(StreamQuality.UHD in eightK.feedTags)
        assertTrue(StreamQuality.RAW in eightK.feedTags)
        assertTrue(eightK.isUnverifiedEightKTag)

        // HEVC / ʰᵉᵛᶜ / H.265 / H265 -> HEVC
        val hevcSuper = BrandChannelQualityParser.parse("AR: beIN Sports 2 ʰᵉᵛᶜ", "bein")
        assertEquals(setOf(StreamQuality.HEVC), hevcSuper.feedTags)
        val h265Dot = BrandChannelQualityParser.parse("AR: beIN Sports 3 H.265", "bein")
        assertEquals(setOf(StreamQuality.HEVC), h265Dot.feedTags)
        val h265Plain = BrandChannelQualityParser.parse("AR: beIN Sports 4 H265", "bein")
        assertEquals(setOf(StreamQuality.HEVC), h265Plain.feedTags)

        // HD / ᴴᴰ
        val hdSuper = BrandChannelQualityParser.parse("AR: beIN Sports 1 ᴴᴰ", "bein")
        assertEquals(setOf(StreamQuality.HD), hdSuper.feedTags)
        assertEquals(StreamQuality.HD, hdSuper.primaryQuality)

        // SD / ˢᴰ / LQ
        val sdSuper = BrandChannelQualityParser.parse("AR: beIN Sports 1 ˢᴰ", "bein")
        assertEquals(setOf(StreamQuality.SD), sdSuper.feedTags)
        val lq = BrandChannelQualityParser.parse("AR: beIN Sports 1 LQ", "bein")
        assertEquals(setOf(StreamQuality.SD), lq.feedTags)

        // Fallback AUTO
        val untagged = BrandChannelQualityParser.parse("AR: beIN Sports NEWS", "bein")
        assertEquals(setOf(StreamQuality.AUTO), untagged.feedTags)
        assertEquals(StreamQuality.AUTO, untagged.primaryQuality)

        // Conflicting `ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ`: preserved, multi-tag, flagged conflict, NOT misclassified as UHD
        val conflicting = BrandChannelQualityParser.parse("ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ", "bein")
        assertEquals(setOf(StreamQuality.UHD, StreamQuality.SD), conflicting.feedTags)
        assertTrue(conflicting.conflict)
        assertEquals(StreamQuality.SD, conflicting.primaryQuality)
        assertTrue(conflicting.displayName.contains("beIN Sports 1"))

        // Divider detection & stripping
        assertTrue(BrandChannelQualityParser.isDividerRow("##### BEIN SPORTS HD #####"))
        assertFalse(BrandChannelQualityParser.computeDisplayName("##### beIN SP⚽RTS #####", "bein").contains("#"))
    }

    @Test
    fun sorting_ordersByConfigurableRawUhdThenHevcHdAutoSd_thenNaturalNews1To9Xtra() {
        val input = listOf(
            parsedChannel(id = 1, raw = "AR: beIN Sports XTRA 1 ᴴᴰ"),
            parsedChannel(id = 2, raw = "AR: beIN Sports 2 ᴴᴰ"),
            parsedChannel(id = 3, raw = "AR: beIN Sports NEWS ᴴᴰ"),
            parsedChannel(id = 4, raw = "AR: beIN Sports 1 ᴴᴰ"),
            parsedChannel(id = 5, raw = "AR: beIN Sports 1 ʰᵉᵛᶜ"),
            parsedChannel(id = 6, raw = "AR: beIN Sports 1 ᴿᴬᵂ"),
            parsedChannel(id = 7, raw = "AR: beIN Sports 1 ᵁᴴᴰ"),
            parsedChannel(id = 8, raw = "AR: beIN Sports 1"),
            parsedChannel(id = 9, raw = "AR: beIN Sports 1 ˢᴰ")
        )

        // RAW_FIRST: RAW(6) > UHD(7) > HEVC(5) > HD[NEWS(3), 1(4), 2(2), XTRA 1(1)] > AUTO(8) > SD(9)
        val rawFirst = BrandChannelFilterEngine.sortChannels(input, BrandQualityPriority.RAW_FIRST)
        assertEquals(listOf(6L, 7L, 5L, 3L, 4L, 2L, 1L, 8L, 9L), rawFirst.map { it.streamId })

        // UHD_FIRST: UHD(7) > RAW(6) > HEVC(5) > HD[NEWS(3), 1(4), 2(2), XTRA 1(1)] > AUTO(8) > SD(9)
        val uhdFirst = BrandChannelFilterEngine.sortChannels(input, BrandQualityPriority.UHD_FIRST)
        assertEquals(listOf(7L, 6L, 5L, 3L, 4L, 2L, 1L, 8L, 9L), uhdFirst.map { it.streamId })
    }

    @Test
    fun filterChips_supportAllRawUhdHevcHdAndSecondarySd_andHandleMultiTagAndConflictingSd() {
        assertEquals(
            listOf(
                BrandQualityFilter.ALL,
                BrandQualityFilter.RAW,
                BrandQualityFilter.UHD,
                BrandQualityFilter.HEVC,
                BrandQualityFilter.HD
            ),
            BrandQualityFilter.PRIMARY_FILTERS
        )
        assertTrue(BrandQualityFilter.SD.isSecondary)

        val uhdRaw = parsedChannel(id = 10, raw = "ᵁᴴᴰ: beIN Sp⚽rts 1 ᴿᴬᵂ")
        val hevc = parsedChannel(id = 11, raw = "AR: beIN Sp⚽rts 1 ʰᵉᵛᶜ")
        val hd = parsedChannel(id = 12, raw = "AR: beIN Sp⚽rts 1 ᴴᴰ")
        val uhdSdConflict = parsedChannel(id = 13, raw = "ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ")
        val divider = parsedChannel(id = 14, raw = "##### BEIN SPORTS #####")
        val auto = parsedChannel(id = 15, raw = "AR: beIN Sp⚽rts NEWS")

        val list = listOf(uhdRaw, hevc, hd, uhdSdConflict, divider, auto)

        // Divider is ignored; conflicting UHD+SD is kept in ALL and SD, NOT misclassified into UHD
        val all = BrandChannelFilterEngine.filterChannels(list, BrandQualityFilter.ALL)
        assertEquals(5, all.size)
        assertTrue(all.any { it.streamId == 13L && it.rawName == "ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ" })

        val onlyRaw = BrandChannelFilterEngine.filterChannels(list, BrandQualityFilter.RAW)
        assertEquals(listOf(10L), onlyRaw.map { it.streamId })

        val onlyUhd = BrandChannelFilterEngine.filterChannels(list, BrandQualityFilter.UHD)
        assertEquals(listOf(10L), onlyUhd.map { it.streamId })

        val onlyHevc = BrandChannelFilterEngine.filterChannels(list, BrandQualityFilter.HEVC)
        assertEquals(listOf(11L), onlyHevc.map { it.streamId })

        val onlyHd = BrandChannelFilterEngine.filterChannels(list, BrandQualityFilter.HD)
        assertEquals(listOf(12L), onlyHd.map { it.streamId })

        val onlySd = BrandChannelFilterEngine.filterChannels(list, BrandQualityFilter.SD)
        assertEquals(listOf(13L), onlySd.map { it.streamId })

        val counts = BrandChannelFilterEngine.computeQualityCounts(list)
        assertEquals(5, counts[BrandQualityFilter.ALL])
        assertEquals(1, counts[BrandQualityFilter.RAW])
        assertEquals(1, counts[BrandQualityFilter.UHD])
        assertEquals(1, counts[BrandQualityFilter.HEVC])
        assertEquals(1, counts[BrandQualityFilter.HD])
        assertEquals(1, counts[BrandQualityFilter.SD])
    }

    @Test
    fun beinShelfCurator_curatesSportsWithHdPrimaryAndRawFallback_uhd_raw8k_andEntertainment() {
        val pool = buildList {
            // Divider rows that must always be ignored
            add(parsedChannel(id = 999001, catId = "442", raw = "##### BEIN SPORTS HD #####"))
            add(parsedChannel(id = 999002, catId = "454", raw = "##### BEIN UHD #####"))

            // Default NEWS + 1..9 primaries (intentionally omit #2 primary 264190 to verify RAW fallback 264129!)
            add(parsedChannel(id = 264193, catId = "442", raw = "AR: beIN Sp⚽rts NEWS ᴴᴰ"))
            add(parsedChannel(id = 264132, catId = "446", raw = "AR: beIN Sp⚽rts NEWS ᴿᴬᵂ"))
            add(parsedChannel(id = 264191, catId = "442", raw = "AR: beIN Sp⚽rts 1 ᴴᴰ"))
            add(parsedChannel(id = 264130, catId = "446", raw = "AR: beIN Sp⚽rts 1 ᴿᴬᵂ"))
            // #2 primary 264190 missing -> should pick 264129 fallback
            add(parsedChannel(id = 264129, catId = "446", raw = "AR: beIN Sp⚽rts 2 ᴿᴬᵂ"))
            add(parsedChannel(id = 264189, catId = "442", raw = "AR: beIN Sp⚽rts 3 ᴴᴰ"))
            add(parsedChannel(id = 264188, catId = "442", raw = "AR: beIN Sp⚽rts 4 ᴴᴰ"))
            add(parsedChannel(id = 264187, catId = "442", raw = "AR: beIN Sp⚽rts 5 ᴴᴰ"))
            add(parsedChannel(id = 264186, catId = "442", raw = "AR: beIN Sp⚽rts 6 ᴴᴰ"))
            add(parsedChannel(id = 264185, catId = "442", raw = "AR: beIN Sp⚽rts 7 ᴴᴰ"))
            add(parsedChannel(id = 264184, catId = "442", raw = "AR: beIN Sp⚽rts 8 ᴴᴰ"))
            add(parsedChannel(id = 264183, catId = "442", raw = "AR: beIN Sp⚽rts 9 ᴴᴰ"))

            // Extras
            add(parsedChannel(id = 264182, catId = "442", raw = "AR: beIN Sp⚽rts XTRA 1 ᴴᴰ"))
            add(parsedChannel(id = 264181, catId = "442", raw = "AR: beIN Sp⚽rts XTRA 2 ᴴᴰ"))
            add(parsedChannel(id = 264180, catId = "442", raw = "AR: beIN Sp⚽rts XTRA 3 ᴴᴰ"))
            add(parsedChannel(id = 264171, catId = "442", raw = "AR: beIN Sp⚽rts NBA ᴴᴰ"))
            add(parsedChannel(id = 263976, catId = "442", raw = "AR: beIN Sp⚽rts AFC ᴴᴰ"))
            add(parsedChannel(id = 263975, catId = "442", raw = "AR: beIN Sp⚽rts AFC 1 ᴴᴰ"))
            add(parsedChannel(id = 263974, catId = "442", raw = "AR: beIN Sp⚽rts AFC 2 ᴴᴰ"))
            add(parsedChannel(id = 263973, catId = "442", raw = "AR: beIN Sp⚽rts AFC 3 ᴴᴰ"))

            // UHD tab (cat 454 ᴴᴰ, plus an SD row in 454 that must be skipped)
            listOf(264086L, 264085L, 264084L, 264083L, 264082L, 264081L, 264080L, 264079L, 264078L).forEachIndexed { idx, id ->
                add(parsedChannel(id = id, catId = "454", raw = "ᵁᴴᴰ: beIN Sp⚽rts ${idx + 1} ᴴᴰ"))
            }
            add(parsedChannel(id = 264077L, catId = "454", raw = "ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ"))

            // RAW / 8K tab (cat 447)
            add(parsedChannel(id = 285645L, catId = "447", raw = "⁸ᴷ: beIN Sp⚽rts NEWS ᴿᴬᵂ"))
            listOf(285643L, 285642L, 285641L, 285640L, 285639L, 285638L, 285637L, 285636L, 285635L).forEachIndexed { idx, id ->
                add(parsedChannel(id = id, catId = "447", raw = "⁸ᴷ: beIN Sp⚽rts ${idx + 1} ᴿᴬᵂ"))
            }

            // Entertainment tab (cat 484)
            add(parsedChannel(id = 268762L, catId = "484", raw = "AR: beIN MOVIES 1 ᴴᴰ"))
            add(parsedChannel(id = 268761L, catId = "484", raw = "AR: beIN MOVIES 2 ᴴᴰ"))
            add(parsedChannel(id = 268760L, catId = "484", raw = "AR: beIN MOVIES 3 ᴴᴰ"))
            add(parsedChannel(id = 268759L, catId = "484", raw = "AR: beIN MOVIES 4 ᴴᴰ"))
            add(parsedChannel(id = 268758L, catId = "484", raw = "AR: beIN SERIES 1 ᴴᴰ"))
            add(parsedChannel(id = 268757L, catId = "484", raw = "AR: beIN SERIES 2 ᴴᴰ"))
            add(parsedChannel(id = 268756L, catId = "484", raw = "AR: beIN DRAMA ᴴᴰ"))
            add(parsedChannel(id = 268754L, catId = "484", raw = "AR: JEEM TV ᴴᴰ"))
            add(parsedChannel(id = 268751L, catId = "484", raw = "AR: NAT GEO WILD ᴴᴰ"))
        }

        val sports = BeinShelfCurator.channelsForTab(pool, BeinShelfTab.SPORTS)
        assertEquals(
            listOf(
                264193L, 264191L, 264129L, 264189L, 264188L, 264187L, 264186L, 264185L, 264184L, 264183L,
                264182L, 264181L, 264180L, 264171L, 263976L, 263975L, 263974L, 263973L
            ),
            sports.map { it.streamId }
        )

        val uhd = BeinShelfCurator.channelsForTab(pool, BeinShelfTab.UHD)
        assertEquals(
            listOf(264086L, 264085L, 264084L, 264083L, 264082L, 264081L, 264080L, 264079L, 264078L),
            uhd.map { it.streamId }
        )
        assertFalse(uhd.any { StreamQuality.SD in it.feedTags })

        val raw8k = BeinShelfCurator.channelsForTab(pool, BeinShelfTab.RAW_8K)
        assertEquals(
            listOf(285645L, 285643L, 285642L, 285641L, 285640L, 285639L, 285638L, 285637L, 285636L, 285635L),
            raw8k.map { it.streamId }
        )
        assertTrue(raw8k.all { it.isUnverifiedEightKTag })

        val entertainment = BeinShelfCurator.channelsForTab(pool, BeinShelfTab.ENTERTAINMENT)
        assertEquals(
            listOf(268762L, 268761L, 268760L, 268759L, 268758L, 268757L, 268756L, 268754L, 268751L),
            entertainment.map { it.streamId }
        )
    }

    @Test
    fun grouping_beinCreatesSeparateSports1And2Shortcuts_andKeepsSinglesFlat() {
        val channels = listOf(
            parsedChannel(id = 101, raw = "GOLD: beIN SP⚽RTS 1 ᵁᴴᴰ 3840P"),
            parsedChannel(id = 102, raw = "FR: BEIN SPORTS 1 ᴴᴰ"),
            parsedChannel(id = 103, raw = "TR VIP: BEIN SPORTS 1 ᴴᴰ+"),
            parsedChannel(id = 201, raw = "ᵁᴴᴰ: beIN Sp⚽rts 2 ᴿᴬᵂ"),
            parsedChannel(id = 202, raw = "VIP: BEIN SPORTS 2 ᴴᴰ"),
            parsedChannel(id = 301, raw = "ᵁᴴᴰ: beIN Sp⚽rts 10 ᴴᴰ"),
            parsedChannel(id = 302, raw = "AR: BEIN SPORTS 10 ᴴᴰ"),
            parsedChannel(id = 401, raw = "AR: beIN GOURMET ᴴᴰ")
        )

        val entries = BrandChannelGroupingEngine.buildEntries(channels, "bein")

        assertEquals(4, entries.size)

        val g1 = entries[0] as BrandChannelListEntry.Group
        val g2 = entries[1] as BrandChannelListEntry.Group
        val g10 = entries[2] as BrandChannelListEntry.Group
        val single = entries[3] as BrandChannelListEntry.Single

        assertEquals("beIN Sports 1", g1.title)
        assertEquals(3, g1.channels.size)
        assertEquals(101L, g1.channels.first().streamId) // UHD ranked first

        assertEquals("beIN Sports 2", g2.title)
        assertEquals(2, g2.channels.size)
        assertEquals(201L, g2.channels.first().streamId) // UHD + RAW ranked first

        assertEquals("beIN Sports 10", g10.title)
        assertEquals(2, g10.channels.size)

        assertEquals("AR: beIN GOURMET ᴴᴰ", single.title)
        assertEquals(401L, single.channel.streamId)
    }

    @Test
    fun grouping_appliesAcrossOtherBrands_likeMbcDaznEurosportAndThmanyah() {
        val daznChannels = listOf(
            parsedChannel(id = 1, raw = "DE: DAZN 1 ᴴᴰ", brandKey = "dazn"),
            parsedChannel(id = 2, raw = "DE: DAZN 1 (MOBILE)", brandKey = "dazn"),
            parsedChannel(id = 3, raw = "DE: DAZN 2 ᴴᴰ", brandKey = "dazn"),
            parsedChannel(id = 4, raw = "DE: DAZN 2 ᴴᴰ (WEB 720P)", brandKey = "dazn"),
            parsedChannel(id = 5, raw = "DE: DAZN BOXING TV ᴴᴰ", brandKey = "dazn")
        )

        val entries = BrandChannelGroupingEngine.buildEntries(daznChannels, "dazn")
        assertEquals(3, entries.size)
        assertEquals("DAZN 1", (entries[0] as BrandChannelListEntry.Group).title)
        assertEquals(2, (entries[0] as BrandChannelListEntry.Group).channels.size)
        assertEquals("DAZN 2", (entries[1] as BrandChannelListEntry.Group).title)
        assertEquals(2, (entries[1] as BrandChannelListEntry.Group).channels.size)
        assertEquals("DE: DAZN BOXING TV ᴴᴰ", (entries[2] as BrandChannelListEntry.Single).title)
    }

    @Test
    fun categoryOverrides_matchExactXtreamCategoryIdTable() {
        assertEquals(listOf("509", "910", "912"), BrandCatalogRegistry.categoryIdsFor("tod"))
        assertEquals(listOf("460", "461", "462", "463", "765", "870"), BrandCatalogRegistry.categoryIdsFor("starz_play"))
        assertEquals(listOf("653", "656", "766", "780"), BrandCatalogRegistry.categoryIdsFor("canal_plus"))
        assertEquals(listOf("705"), BrandCatalogRegistry.categoryIdsFor("dstv"))
        assertEquals(listOf("488", "489", "490"), BrandCatalogRegistry.categoryIdsFor("osn"))
        assertEquals(listOf("684"), BrandCatalogRegistry.categoryIdsFor("tsn"))
        assertEquals(listOf("779"), BrandCatalogRegistry.categoryIdsFor("azam"))
        assertEquals(listOf("925"), BrandCatalogRegistry.categoryIdsFor("noorplay"))
        assertEquals(listOf("610"), BrandCatalogRegistry.categoryIdsFor("exxen"))
        assertEquals(listOf("614"), BrandCatalogRegistry.categoryIdsFor("tabii"))
        assertEquals(listOf("630"), BrandCatalogRegistry.categoryIdsFor("tnt"))
        assertEquals(listOf("473", "591", "592", "642", "668", "669", "691", "803", "928"), BrandCatalogRegistry.categoryIdsFor("dazn"))
        assertEquals(listOf("795", "796", "810", "811", "812", "871", "929", "939"), BrandCatalogRegistry.categoryIdsFor("thmanyah"))
        assertEquals(listOf("429", "430", "431", "481", "482", "495", "496", "546", "835", "873"), BrandCatalogRegistry.categoryIdsFor("mbc_shahid"))
        assertEquals(listOf("442", "443", "444", "445", "446", "447", "449", "450", "452", "454", "455", "605"), BrandCatalogRegistry.categoryIdsFor("bein"))
        assertTrue("484" in BrandCatalogRegistry.queryCategoryIdsFor("bein"))
        assertEquals(listOf("584", "586", "590", "593", "594", "595", "596", "597", "600", "643"), BrandCatalogRegistry.categoryIdsFor("sky"))
        assertEquals(listOf("494", "590", "628", "640"), BrandCatalogRegistry.categoryIdsFor("sky_cinema"))
        assertEquals(listOf("428", "923"), BrandCatalogRegistry.categoryIdsFor("stc"))
        assertEquals(listOf("691", "773"), BrandCatalogRegistry.categoryIdsFor("eurosport"))
        assertEquals(listOf("632", "646", "669"), BrandCatalogRegistry.categoryIdsFor("f1"))
        assertEquals(listOf("788", "808", "809"), BrandCatalogRegistry.categoryIdsFor("ligue1"))
        assertEquals(listOf("584", "884"), BrandCatalogRegistry.categoryIdsFor("tennis"))
        assertTrue(BrandCatalogRegistry.categoryIdsFor("spacetoon").isEmpty())
    }

    @Test
    fun brandMatcher_prioritizesTodOverBein_andMatchesSpacetoonAndStarzplay() {
        assertTrue(BrandCatalogMatcher.matchesBrand("tod", "442", "SA: BEIN SPORT TOD 1 RAW"))
        assertFalse(BrandCatalogMatcher.matchesBrand("bein", "442", "SA: BEIN SPORT TOD 1 RAW"))
        assertTrue(BrandCatalogMatcher.matchesBrand("bein", "442", "AR: BEIN SPORTS 1 4K"))
        assertTrue(BrandCatalogMatcher.matchesBrand("bein", "484", "AR: beIN MOVIES 1 ᴴᴰ"))
        assertTrue(BrandCatalogMatcher.matchesBrand("tod", "910", "TOD SPORTS F PPV 1"))
        assertFalse(BrandCatalogMatcher.isTodChannelName("AR: BEIN TODAY NEWS"))

        assertTrue(BrandCatalogMatcher.matchesBrand("starz_play", "460", "STRAZPLAY ACTION"))
        assertFalse(BrandCatalogMatcher.matchesBrand("starz_play", "428", "STC: STARZPLAY"))
        assertFalse(BrandCatalogMatcher.matchesBrand("starz_play", "481", "MBC: STARZPLAY"))
        assertFalse(BrandCatalogMatcher.matchesBrand("starz_play", "923", "STC: STARZPLAY"))

        assertTrue(BrandCatalogMatcher.matchesBrand("spacetoon", "428", "STC: SPACETOON HD"))
        assertTrue(BrandCatalogMatcher.matchesBrand("spacetoon", "923", "AR: سبيس تون HD"))
        assertFalse(BrandCatalogMatcher.matchesBrand("spacetoon", "428", "STC: MBC 1"))
    }

    private fun parsedChannel(
        id: Long,
        raw: String,
        catId: String = "442",
        brandKey: String = "bein"
    ): BrandResolvedChannel {
        val parsed = BrandChannelQualityParser.parse(raw, brandKey)
        return BrandResolvedChannel(
            streamId = id,
            categoryId = catId,
            displayName = parsed.displayName.ifBlank { raw },
            rawName = raw,
            primaryQuality = parsed.primaryQuality,
            feedTags = parsed.feedTags,
            rank = parsed.rank,
            isUnverifiedEightKTag = parsed.isUnverifiedEightKTag || (brandKey == "bein" && catId == "447"),
            conflict = parsed.conflict,
            brandKey = brandKey
        )
    }
}
