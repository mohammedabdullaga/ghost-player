package com.eliteprime.app.data.model

import com.eliteprime.app.data.local.entity.LiveStream
import com.google.gson.annotations.SerializedName
import java.text.Normalizer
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
                s == "HT" || s == "HALF TIME" || s == "HALFTIME" || s == "BT" || s == "BREAK TIME" -> HALFTIME
                s == "FT" || s == "AET" || s == "PEN" || s == "FT-PENS" || s == "FINAL" || s == "FULL TIME" || s == "MATCH FINISHED" -> FINISHED
                s == "PST" || s == "CANC" || s == "ABD" || s == "POSTPONED" || s == "CANCELED" -> POSTPONED
                s == "1H" || s == "2H" || s == "ET" || s == "P" || s == "PENALTIES" || s == "LIVE" || s == "IN PLAY" || s.endsWith("'") -> LIVE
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
    @SerializedName("channelName") val channelName: String,
    @SerializedName("country") val country: String = "",
    @SerializedName("logoUrl") val logoUrl: String = ""
)

data class MatchGoalEvent(
    @SerializedName("playerName") val playerName: String,
    @SerializedName("assistName") val assistName: String = "",
    @SerializedName("minute") val minute: String = "",
    @SerializedName("detail") val detail: String = "",
    @SerializedName("isHome") val isHome: Boolean = true,
    @SerializedName("playerCutoutUrl") val playerCutoutUrl: String = ""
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
    @SerializedName("idEvent") val idEvent: String,
    @SerializedName("idLeague") val idLeague: String,
    @SerializedName("leagueName") val leagueName: String,
    @SerializedName("leagueBadgeUrl") val leagueBadgeUrl: String = "",
    @SerializedName("homeTeam") val homeTeam: String,
    @SerializedName("awayTeam") val awayTeam: String,
    @SerializedName("homeBadgeUrl") val homeBadgeUrl: String = "",
    @SerializedName("awayBadgeUrl") val awayBadgeUrl: String = "",
    @SerializedName("timestampUtc") val timestampUtc: String = "",
    @SerializedName("dateEvent") val dateEvent: String = "",
    @SerializedName("timeUtc") val timeUtc: String = "",
    @SerializedName("rawStatus") val rawStatus: String = "NS",
    @SerializedName("homeScore") val homeScore: String = "",
    @SerializedName("awayScore") val awayScore: String = "",
    @SerializedName("venue") val venue: String = "",
    @SerializedName("tvChannels") val tvChannels: List<MatchTvBroadcaster> = emptyList()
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
    @SerializedName("stream") val stream: LiveStream,
    @SerializedName("tier") val tier: ChannelMatchTier,
    @SerializedName("matchedLabel") val matchedLabel: String,
    @SerializedName("isArabicChannel") val isArabicChannel: Boolean,
    @SerializedName("score") val score: Int,
    @SerializedName("qualityRank") val qualityRank: Int = 2,
    @SerializedName("qualityLabel") val qualityLabel: String = "",
    @SerializedName("broadcasterLogoUrl") val broadcasterLogoUrl: String = "",
    @SerializedName("countryCode") val countryCode: String = "",
    @SerializedName("displayName") val displayName: String = "",
    @SerializedName("variants") val variants: List<MatchedRadarChannel> = emptyList()
) {
    val hasMultipleVariants: Boolean
        get() = variants.size > 1
}

/**
 * Compact, PII-free representation of a matched logical channel group stored in shared
 * Cloud Firestore (`sports_radar_channels/{eventId}`) so subsequent TV/mobile users resolve
 * matched channels in <100ms via primary-key ObjectBox lookup instead of scanning the full playlist.
 */
data class CachedMatchedChannelGroup(
    @SerializedName("primaryStreamId") val primaryStreamId: Long,
    @SerializedName("variantStreamIds") val variantStreamIds: List<Long>,
    @SerializedName("matchedLabel") val matchedLabel: String,
    @SerializedName("displayName") val displayName: String,
    @SerializedName("isArabicChannel") val isArabicChannel: Boolean,
    @SerializedName("score") val score: Int,
    @SerializedName("broadcasterLogoUrl") val broadcasterLogoUrl: String = "",
    @SerializedName("countryCode") val countryCode: String = ""
)

/**
 * Curated Top 5 clubs from each of Europe's Top 5 leagues (25 elite clubs total:
 * England, Spain, Italy, Germany, France) used to spotlight marquee Today/Tomorrow
 * fixtures on the Home screen across all whitelisted competitions.
 */
object TopEuropeanClubs {
    private val DIACRITICS_REGEX = Regex("\\p{Mn}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    private val CLUB_ALIASES: Set<String> = setOf(
        // England (Premier League) — Top 5
        "manchester city", "man city",
        "arsenal",
        "liverpool",
        "chelsea",
        "manchester united", "man united", "man utd", "manchester utd",

        // Spain (La Liga) — Top 5
        "real madrid",
        "barcelona", "fc barcelona",
        "atletico madrid", "atletico de madrid", "club atletico de madrid", "atl madrid",
        "athletic bilbao", "athletic club", "athletic club bilbao",
        "villarreal",

        // Italy (Serie A) — Top 5
        "inter", "inter milan", "internazionale", "fc internazionale", "fc internazionale milano", "inter milano",
        "milan", "ac milan",
        "juventus", "juve",
        "napoli", "ssc napoli",
        "roma", "as roma",

        // Germany (Bundesliga) — Top 5
        "bayern munich", "bayern munchen", "fc bayern munich", "fc bayern munchen", "fc bayern",
        "borussia dortmund", "dortmund", "bvb", "bvb dortmund",
        "bayer leverkusen", "bayer 04 leverkusen", "leverkusen",
        "rb leipzig", "leipzig", "rasenballsport leipzig",
        "eintracht frankfurt", "sg eintracht frankfurt", "frankfurt",

        // France (Ligue 1) — Top 5
        "paris saint germain", "paris sg", "psg",
        "marseille", "olympique marseille", "olympique de marseille", "om",
        "monaco", "as monaco",
        "lyon", "olympique lyon", "olympique lyonnais", "ol",
        "lille", "losc", "losc lille", "lille osc"
    )

    internal fun normalizeTeamName(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val withoutAccents = DIACRITICS_REGEX.replace(decomposed, "")
        return NON_ALNUM_REGEX.replace(withoutAccents.lowercase(Locale.US), " ").trim()
    }

    fun isTopClub(teamName: String): Boolean {
        val norm = normalizeTeamName(teamName)
        if (norm.isEmpty()) return false
        if (norm in CLUB_ALIASES) return true
        // Handle common trailing club suffixes like "Arsenal FC", "Real Madrid CF", "Villarreal CF"
        val strippedSuffix = norm
            .removeSuffix(" fc")
            .removeSuffix(" cf")
            .trim()
        if (strippedSuffix != norm && strippedSuffix in CLUB_ALIASES) return true
        val strippedPrefix = norm
            .removePrefix("fc ")
            .removePrefix("cf ")
            .trim()
        return strippedPrefix != norm && strippedPrefix in CLUB_ALIASES
    }

    fun isTopClubMatch(match: RadarMatch): Boolean =
        isTopClub(match.homeTeam) || isTopClub(match.awayTeam)

    /**
     * Filters matches to Today/Tomorrow fixtures featuring at least one Top-5×5 European club,
     * sorted by: LIVE/HT first -> UPCOMING (soonest kickoff first, double-top-club tie-break)
     * -> POSTPONED -> FINISHED (most recent first), capped to [limit] cards.
     *
     * Accepts matches within either the local Today/Tomorrow window OR the active UTC sports
     * matchday window (`todayUtc..todayUtc+1`), and NEVER drops a currently LIVE/HT fixture
     * across local midnight (e.g., 00:00–03:00 AM in UTC+3 while European evening games are
     * still in progress or just finished).
     */
    fun filterHomeMatches(
        matches: List<RadarMatch>,
        limit: Int = 20,
        zoneId: ZoneId = ZoneId.systemDefault(),
        todayLocal: LocalDate = LocalDate.now(zoneId),
        todayUtc: LocalDate = LocalDate.now(ZoneOffset.UTC)
    ): List<RadarMatch> {
        val tomorrowUtc = todayUtc.plusDays(1)
        return matches
            .asSequence()
            .filter { match ->
                if (!isTopClubMatch(match)) return@filter false
                if (match.status.isLiveNow) return@filter true
                val day = match.matchDayRelation(zoneId = zoneId, todayLocal = todayLocal)
                if (day == MatchDayRelation.TODAY || day == MatchDayRelation.TOMORROW) {
                    return@filter true
                }
                val utcDate = match.localKickoffInstant()?.atZone(ZoneOffset.UTC)?.toLocalDate()
                    ?: runCatching { LocalDate.parse(match.dateEvent.trim()) }.getOrNull()
                utcDate == todayUtc || utcDate == tomorrowUtc
            }
            .distinctBy { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } }
            .sortedWith(
                compareBy<RadarMatch> { statusSortRank(it.status) }
                    .thenBy { match ->
                        val instant = match.localKickoffInstant()
                        if (match.status == RadarMatchStatus.FINISHED) {
                            -(instant?.epochSecond ?: Long.MIN_VALUE)
                        } else {
                            instant?.epochSecond ?: Long.MAX_VALUE
                        }
                    }
                    .thenByDescending { match ->
                        (if (isTopClub(match.homeTeam)) 1 else 0) +
                            (if (isTopClub(match.awayTeam)) 1 else 0)
                    }
                    .thenBy { it.homeTeam.lowercase(Locale.US) }
            )
            .take(limit)
            .toList()
    }

    private fun statusSortRank(status: RadarMatchStatus): Int = when (status) {
        RadarMatchStatus.LIVE, RadarMatchStatus.HALFTIME -> 0
        RadarMatchStatus.NOT_STARTED -> 1
        RadarMatchStatus.POSTPONED -> 2
        RadarMatchStatus.FINISHED -> 3
    }
}
