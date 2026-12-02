package com.eliteprime.app.data.model

import com.eliteprime.app.data.local.entity.LiveStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class WhitelistedLeague(
    val id: String,
    val espnSlug: String,
    val displayNameEn: String,
    val displayNameAr: String,
    val isCup: Boolean,
    val officialNetworks: List<String>
) {
    // ---- Major Leagues & Continental Tournaments ----
    PREMIER_LEAGUE(
        id = "4328",
        espnSlug = "eng.1",
        displayNameEn = "Premier League",
        displayNameAr = "الدوري الإنجليزي",
        isCup = false,
        officialNetworks = listOf("beIN Sports", "Sky Sports", "TNT Sports", "Canal+ Foot", "Canal+ Sport", "DAZN", "USA Network", "Peacock")
    ),
    LA_LIGA(
        id = "4335",
        espnSlug = "esp.1",
        displayNameEn = "La Liga",
        displayNameAr = "الدوري الإسباني",
        isCup = false,
        officialNetworks = listOf("beIN Sports", "Movistar LaLiga", "DAZN", "Premier Sports", "ESPN")
    ),
    SERIE_A(
        id = "4332",
        espnSlug = "ita.1",
        displayNameEn = "Serie A",
        displayNameAr = "الدوري الإيطالي",
        isCup = false,
        officialNetworks = listOf("AD Sports", "STARZPLAY", "DAZN", "Sky Sport", "TNT Sports", "Paramount+", "beIN Sports")
    ),
    BUNDESLIGA(
        id = "4331",
        espnSlug = "ger.1",
        displayNameEn = "Bundesliga",
        displayNameAr = "الدوري الألماني",
        isCup = false,
        officialNetworks = listOf("beIN Sports", "Sky Sport", "DAZN", "ESPN")
    ),
    LIGUE_1(
        id = "4334",
        espnSlug = "fra.1",
        displayNameEn = "Ligue 1",
        displayNameAr = "الدوري الفرنسي",
        isCup = false,
        officialNetworks = listOf("beIN Sports", "DAZN", "Canal+ Foot", "Canal+ Sport")
    ),
    UEFA_CHAMPIONS_LEAGUE(
        id = "4480",
        espnSlug = "uefa.champions",
        displayNameEn = "Champions League",
        displayNameAr = "دوري أبطال أوروبا",
        isCup = false,
        officialNetworks = listOf("beIN Sports", "TNT Sports", "Movistar Liga", "Canal+ Foot", "Canal+ Sport", "DAZN", "Sky Sport", "CBS Sports", "Paramount+")
    ),
    UEFA_EUROPA_LEAGUE(
        id = "4481",
        espnSlug = "uefa.europa",
        displayNameEn = "Europa League",
        displayNameAr = "الدوري الأوروبي",
        isCup = false,
        officialNetworks = listOf("beIN Sports", "TNT Sports", "Movistar Liga", "Canal+ Foot", "Canal+ Sport", "DAZN", "Sky Sport", "Paramount+")
    ),
    AFC_CHAMPIONS_LEAGUE_ELITE(
        id = "4804",
        espnSlug = "afc.champions",
        displayNameEn = "AFC Champions League",
        displayNameAr = "دوري أبطال آسيا للنخبة",
        isCup = false,
        officialNetworks = listOf("beIN Sports", "SSC", "Alkass", "AD Sports", "Thmanyah", "DAZN")
    ),

    // ---- Major Domestic Cups ----
    FA_CUP(
        id = "4482",
        espnSlug = "eng.fa",
        displayNameEn = "English FA Cup",
        displayNameAr = "كأس الاتحاد الإنجليزي",
        isCup = true,
        officialNetworks = listOf("beIN Sports", "TNT Sports", "ESPN", "DAZN")
    ),
    EFL_CARABAO_CUP(
        id = "4570",
        espnSlug = "eng.league_cup",
        displayNameEn = "EFL Carabao Cup",
        displayNameAr = "كأس الرابطة الإنجليزية",
        isCup = true,
        officialNetworks = listOf("beIN Sports", "Sky Sports", "Paramount+", "DAZN")
    ),
    COPA_DEL_REY(
        id = "4483",
        espnSlug = "esp.copa_del_rey",
        displayNameEn = "Copa del Rey",
        displayNameAr = "كأس ملك إسبانيا",
        isCup = true,
        officialNetworks = listOf("SSC", "beIN Sports", "Movistar Liga", "ESPN", "DAZN")
    ),
    COPPA_ITALIA(
        id = "4506",
        espnSlug = "ita.coppa_italia",
        displayNameEn = "Coppa Italia",
        displayNameAr = "كأس إيطاليا",
        isCup = true,
        officialNetworks = listOf("AD Sports", "STARZPLAY", "Premier Sports", "Paramount+", "DAZN", "beIN Sports")
    ),
    DFB_POKAL(
        id = "4484",
        espnSlug = "ger.dfb_pokal",
        displayNameEn = "DFB-Pokal",
        displayNameAr = "كأس ألمانيا",
        isCup = true,
        officialNetworks = listOf("Dubai Sports", "beIN Sports", "Sky Sport", "ESPN", "DAZN")
    ),
    COUPE_DE_FRANCE(
        id = "4485",
        espnSlug = "fra.coupe_de_france",
        displayNameEn = "Coupe de France",
        displayNameAr = "كأس فرنسا",
        isCup = true,
        officialNetworks = listOf("beIN Sports", "Canal+ Foot", "Canal+ Sport", "FOX Sports", "DAZN")
    ),
    SAUDI_KING_CUP(
        id = "4898",
        espnSlug = "ksa.kings_cup",
        displayNameEn = "Saudi King Cup",
        displayNameAr = "كأس خادم الحرمين",
        isCup = true,
        officialNetworks = listOf("SSC", "Thmanyah", "beIN Sports", "DAZN")
    );

    companion object {
        val ALL_IDS: Set<String> = entries.map { it.id }.toSet()

        fun fromId(id: String?): WhitelistedLeague? = entries.firstOrNull { it.id == id }
    }
}

enum class RadarMatchStatus {
    NOT_STARTED,
    LIVE,
    HALFTIME,
    FINISHED,
    POSTPONED;

    val isLiveNow: Boolean get() = this == LIVE || this == HALFTIME

    companion object {
        fun fromRaw(raw: String?): RadarMatchStatus {
            val s = raw?.trim()?.uppercase(Locale.US).orEmpty()
            return when {
                s.isEmpty() || s == "NS" || s == "NOT STARTED" || s == "SCHEDULED" || s == "TIME TO BE DEFINED" || s == "TBD" -> NOT_STARTED
                s == "HT" || s == "HALF TIME" || s == "HALFTIME" -> HALFTIME
                s == "FT" || s == "AET" || s == "PEN" || s == "FT-PENS" || s == "FINAL" || s == "FULL TIME" || s == "MATCH FINISHED" -> FINISHED
                s == "PST" || s == "CANC" || s == "ABD" || s == "POSTPONED" || s == "CANCELED" -> POSTPONED
                s == "1H" || s == "2H" || s == "ET" || s == "LIVE" || s == "IN PLAY" || s.endsWith("'") -> LIVE
                else -> NOT_STARTED
            }
        }
    }
}

enum class MatchDayRelation {
    TODAY,
    TOMORROW,
    OTHER
}

data class MatchTvBroadcaster(
    val channelName: String,
    val country: String = "",
    val logoUrl: String = ""
)

data class MatchGoalEvent(
    val playerName: String,
    val assistName: String = "",
    val minute: String = "",
    val detail: String = "",
    val isHome: Boolean = true,
    val playerCutoutUrl: String = ""
) {
    val isPenalty: Boolean
        get() = detail.contains("penalty", ignoreCase = true)

    val isOwnGoal: Boolean
        get() = detail.contains("own goal", ignoreCase = true)

    val minuteSortValue: Int
        get() = minute.trim().substringBefore("+").filter { it.isDigit() }.toIntOrNull() ?: 999

    val extraMinuteSortValue: Int
        get() = if ('+' in minute) {
            minute.substringAfter("+").filter { it.isDigit() }.toIntOrNull() ?: 0
        } else {
            0
        }

    val formattedMinute: String
        get() {
            val clean = minute.trim()
            if (clean.isEmpty()) return ""
            return if (clean.endsWith("'")) clean else "$clean'"
        }

    val playerCutoutSmallUrl: String
        get() = playerCutoutUrl.toSmallSportsDbImage()
}

data class RadarMatch(
    val idEvent: String,
    val idLeague: String,
    val leagueName: String,
    val leagueBadgeUrl: String = "",
    val homeTeam: String,
    val awayTeam: String,
    val homeBadgeUrl: String = "",
    val awayBadgeUrl: String = "",
    val timestampUtc: String = "",
    val dateEvent: String = "",
    val timeUtc: String = "",
    val rawStatus: String = "NS",
    val homeScore: String = "",
    val awayScore: String = "",
    val venue: String = "",
    val tvChannels: List<MatchTvBroadcaster> = emptyList()
) {
    val status: RadarMatchStatus
        get() = RadarMatchStatus.fromRaw(rawStatus)

    val homeBadgeSmallUrl: String
        get() = homeBadgeUrl.toSmallSportsDbImage()

    val awayBadgeSmallUrl: String
        get() = awayBadgeUrl.toSmallSportsDbImage()

    val leagueBadgeSmallUrl: String
        get() = leagueBadgeUrl.toSmallSportsDbImage()

    fun localKickoffInstant(): Instant? {
        val raw = timestampUtc.trim()
        if (raw.isNotEmpty()) {
            // Try ISO-8601 instant with seconds (e.g., "2026-04-12T18:30:00Z")
            runCatching { return Instant.parse(raw) }
            // Try ISO-8601 offset datetime (also supports omitted seconds like ESPN's "2026-12-02T19:30Z")
            runCatching { return OffsetDateTime.parse(raw).toInstant() }
            // TheSportsDB sometimes omits trailing Z (e.g., "2026-04-12T19:00:00")
            runCatching {
                val normalized = raw.replace(" ", "T")
                val ldt = LocalDateTime.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                return ldt.toInstant(ZoneOffset.UTC)
            }
        }
        if (dateEvent.isNotBlank() && timeUtc.isNotBlank()) {
            runCatching {
                val cleanTime = timeUtc.trim().substringBefore("+").substringBefore("Z")
                val ldt = LocalDateTime.parse("${dateEvent.trim()}T$cleanTime", DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                return ldt.toInstant(ZoneOffset.UTC)
            }
        }
        return null
    }

    fun matchDayRelation(
        zoneId: ZoneId = ZoneId.systemDefault(),
        todayLocal: LocalDate = LocalDate.now(zoneId)
    ): MatchDayRelation {
        val instant = localKickoffInstant()
        val matchDate = instant?.atZone(zoneId)?.toLocalDate()
            ?: runCatching { LocalDate.parse(dateEvent.trim()) }.getOrNull()
            ?: return MatchDayRelation.TODAY

        return when (matchDate) {
            todayLocal -> MatchDayRelation.TODAY
            todayLocal.plusDays(1) -> MatchDayRelation.TOMORROW
            else -> MatchDayRelation.OTHER
        }
    }

    fun formatLocalKickoffTime(zoneId: ZoneId = ZoneId.systemDefault()): String {
        val instant = localKickoffInstant() ?: return timeUtc.take(5).ifBlank { "--:--" }
        val localDateTime = instant.atZone(zoneId)
        return DateTimeFormatter.ofPattern("HH:mm", Locale.US).format(localDateTime)
    }

    fun formatShortDate(zoneId: ZoneId = ZoneId.systemDefault()): String {
        val instant = localKickoffInstant() ?: return dateEvent.takeLast(5)
        return DateTimeFormatter.ofPattern("MMM d", Locale.US).format(instant.atZone(zoneId))
    }
}

fun String.toSmallSportsDbImage(): String {
    val trimmed = trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.endsWith("/small") || trimmed.endsWith("/tiny") || trimmed.endsWith("/preview")) {
        return trimmed
    }
    return if (trimmed.contains("thesportsdb.com", ignoreCase = true)) {
        "$trimmed/small"
    } else {
        trimmed
    }
}

enum class SportsRadarSource {
    FIRESTORE,
    IN_MEMORY_CACHE,
    LOCAL_FALLBACK_CACHE,
    THESPORTSDB_V2_PREMIUM,
    ESPN_LIVE_FALLBACK,
    THESPORTSDB_LIVE_FALLBACK
}

data class SportsRadarResult(
    val dateUtc: String,
    val matches: List<RadarMatch>,
    val source: SportsRadarSource,
    val updatedAtEpochMs: Long
)

enum class ChannelMatchTier {
    TIER_1_BROADCASTER,
    TIER_2_LEAGUE_NETWORK
}

data class MatchedRadarChannel(
    val stream: LiveStream,
    val tier: ChannelMatchTier,
    val matchedLabel: String,
    val isArabicChannel: Boolean,
    val score: Int,
    val qualityRank: Int = 2,
    val qualityLabel: String = "",
    val broadcasterLogoUrl: String = "",
    val countryCode: String = "",
    val displayName: String = "",
    val variants: List<MatchedRadarChannel> = emptyList()
) {
    val hasMultipleVariants: Boolean
        get() = variants.size > 1
}
