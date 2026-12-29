package com.eliteprime.app.data.remote

import com.eliteprime.app.domain.model.LiveStreamFormatMode
import com.eliteprime.app.domain.model.StreamType
import java.net.URLDecoder
import java.net.URLEncoder

object XtreamUrlFactory {
    private const val UTF_8 = "UTF-8"

    data class LivePlaybackPlan(
        val primaryUrl: String,
        val streamType: StreamType,
        val formatMode: LiveStreamFormatMode,
        val fallbackUrls: List<String>
    )

    fun encode(value: String): String {
        return URLEncoder.encode(value, UTF_8).replace("+", "%20")
    }

    fun decode(value: String): String {
        return URLDecoder.decode(value, UTF_8)
    }

    fun buildPlaybackUrl(
        serverUrl: String,
        username: String,
        password: String,
        kind: String, // live, movie, series
        streamId: Long,
        extension: String? = null
    ): String {
        val ext = extension ?: when (kind) {
            "live" -> "ts"
            else -> "mp4"
        }
        return serverUrl.trimEnd('/') + "/$kind/" +
            encode(username) + "/" +
            encode(password) + "/" +
            streamId.toString() + "." + ext
    }

    /**
     * Builds the ordered primary URL, [StreamType], and cross-host + cross-format fallbacks for Live TV.
     * - [LiveStreamFormatMode.HLS] / [LiveStreamFormatMode.M3U8]: tries `.m3u8` on primary host,
     *   then `.m3u8` on alternate active hosts, then `.ts` on primary and alternate hosts.
     * - [LiveStreamFormatMode.MPEG_TS]: tries `.ts` on primary host,
     *   then `.ts` on alternate active hosts, then `.m3u8` on primary and alternate hosts.
     */
    fun buildLivePlaybackPlan(
        serverUrl: String,
        username: String,
        password: String,
        streamId: Long,
        formatMode: LiveStreamFormatMode,
        alternateHostUrls: List<String> = emptyList()
    ): LivePlaybackPlan {
        val effectiveMode = if (formatMode == LiveStreamFormatMode.AUTO) {
            LiveStreamFormatMode.HLS
        } else {
            formatMode
        }
        val primaryExt = if (effectiveMode == LiveStreamFormatMode.MPEG_TS) "ts" else "m3u8"
        val secondaryExt = if (primaryExt == "m3u8") "ts" else "m3u8"
        val primaryStreamType = if (primaryExt == "m3u8") StreamType.HLS else StreamType.MPEG_TS

        val primaryBase = serverUrl.trimEnd('/')
        val otherBases = alternateHostUrls
            .map { it.trim().trimEnd('/') }
            .filter { it.isNotBlank() && !it.equals(primaryBase, ignoreCase = true) }
            .distinctBy { it.lowercase() }

        val primaryUrl = buildPlaybackUrl(primaryBase, username, password, "live", streamId, primaryExt)
        val fallbacks = buildList {
            otherBases.forEach { hostBase ->
                add(buildPlaybackUrl(hostBase, username, password, "live", streamId, primaryExt))
            }
            add(buildPlaybackUrl(primaryBase, username, password, "live", streamId, secondaryExt))
            otherBases.forEach { hostBase ->
                add(buildPlaybackUrl(hostBase, username, password, "live", streamId, secondaryExt))
            }
        }.distinct().filter { it != primaryUrl }

        return LivePlaybackPlan(
            primaryUrl = primaryUrl,
            streamType = primaryStreamType,
            formatMode = effectiveMode,
            fallbackUrls = fallbacks
        )
    }

    /**
     * Builds all standard Xtream Codes Catch-Up / Timeshift URL candidates for a given program
     * (startEpochSec and endEpochSec in epoch seconds, and optional rawServerStart from EPG).
     * Mirrors the standard Xtream Codes / Xtream UI catch-up URL resolution:
     * 1. /timeshift/{user}/{pass}/{durationMin}/{start}/{streamId}.{ext}
     * 2. /streaming/timeshift.php?username=...&password=...&stream=...&duration=...&start=...
     * 3. /timeshifts/{user}/{pass}/{durationMin}/{streamId}/{start}.{ext}
     */
    fun buildCatchUpUrls(
        serverUrl: String,
        username: String,
        password: String,
        streamId: Long,
        startEpochSec: Long,
        endEpochSec: Long,
        rawServerStart: String? = null,
        extensions: List<String> = listOf("ts", "m3u8")
    ): List<String> {
        val dateFormatUtc = java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.ROOT).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val formattedStartUtc = dateFormatUtc.format(java.util.Date(startEpochSec * 1000L))

        // Also extract raw server start time string formatted as yyyy-MM-dd:HH-mm if available
        // e.g. "2026-11-19 13:00:00" -> "2026-11-19:13-00"
        val serverStartCandidate = rawServerStart?.trim()?.let { raw ->
            val cleaned = raw.replace('/', '-').replace(' ', ':')
            // Match "yyyy-MM-dd:HH:mm:ss" -> "yyyy-MM-dd:HH-mm"
            if (cleaned.length >= 16) {
                cleaned.substring(0, 10) + ":" + cleaned.substring(11, 13) + "-" + cleaned.substring(14, 16)
            } else null
        }

        val startVariants = listOfNotNull(formattedStartUtc, serverStartCandidate).distinct()
        val durationMinutes = ((endEpochSec - startEpochSec) / 60L).coerceAtLeast(1L)
        val base = serverUrl.trimEnd('/')
        val u = encode(username)
        val p = encode(password)
        val dur = encode(durationMinutes.toString())
        val sid = encode(streamId.toString())

        return startVariants.flatMap { startStr ->
            // Support both literal colon ":" and URL-encoded "%3A" (some nginx rewrites match literal :)
            val encodedStart = encode(startStr)
            val literalStart = startStr.replace("%3A", ":")

            extensions.distinct().flatMap { ext ->
                val e = encode(ext)
                listOf(
                    "$base/timeshift/$u/$p/$dur/$literalStart/$sid.$e",
                    "$base/timeshift/$u/$p/$dur/$encodedStart/$sid.$e",
                    "$base/streaming/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encodedStart&extension=$e",
                    "$base/streaming/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encodedStart",
                    "$base/timeshifts/$u/$p/$dur/$sid/$literalStart.$e",
                    "$base/timeshifts/$u/$p/$dur/$sid/$encodedStart.$e",
                    "$base/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encodedStart&extension=$e",
                    "$base/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encodedStart"
                )
            }
        }.distinct()
    }

    /**
     * Given a primary `/timeshift/{u}/{p}/{dur}/{start}/{sid}.{ext}` URL and optional alternate host URLs,
     * produces all remaining Xtream catch-up fallback URL formats (.ts, .m3u8, /timeshifts/, timeshift.php)
     * including common server timezone offsets.
     */
    fun buildCatchUpFallbacksFromPrimary(
        primaryUrl: String,
        hostUrls: List<String> = emptyList()
    ): List<String> {
        val marker = "/timeshift/"
        val idx = primaryUrl.indexOf(marker)
        if (idx <= 0) return emptyList()

        val primaryBase = primaryUrl.substring(0, idx).trimEnd('/')
        val tail = primaryUrl.substring(idx + marker.length)
        val parts = tail.split("/")
        if (parts.size < 5) return emptyList()

        val u = parts[0]
        val p = parts[1]
        val dur = parts[2]
        val startEnc = parts[3]
        val sidAndExt = parts[4]
        val sid = sidAndExt.substringBeforeLast(".")

        val literalStart = startEnc.replace("%3A", ":")

        // Parse date to generate potential timezone offset variations (e.g. server local vs UTC)
        val parsedDate = runCatching {
            java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.ROOT).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.parse(literalStart)
        }.getOrNull()

        val startCandidates = buildList {
            add(literalStart)
            if (parsedDate != null) {
                val sdf = java.text.SimpleDateFormat("yyyy-MM-dd:HH-mm", java.util.Locale.ROOT).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                for (offsetHours in listOf(-3, -2, -1, 1, 2, 3)) {
                    val shifted = java.util.Date(parsedDate.time + offsetHours * 3600_000L)
                    add(sdf.format(shifted))
                }
            }
        }.distinct()

        val bases = (listOf(primaryBase) + hostUrls.map { it.trimEnd('/') }).distinct()
        val extensions = listOf("ts", "m3u8")

        return bases.flatMap { base ->
            startCandidates.flatMap { startStr ->
                val literal = startStr.replace("%3A", ":")
                val encoded = encode(literal)

                extensions.flatMap { ext ->
                    listOf(
                        "$base/timeshift/$u/$p/$dur/$literal/$sid.$ext",
                        "$base/timeshift/$u/$p/$dur/$encoded/$sid.$ext",
                        "$base/streaming/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encoded&extension=$ext",
                        "$base/streaming/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encoded",
                        "$base/timeshifts/$u/$p/$dur/$sid/$literal.$ext",
                        "$base/timeshifts/$u/$p/$dur/$sid/$encoded.$ext",
                        "$base/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encoded&extension=$ext",
                        "$base/timeshift.php?username=$u&password=$p&stream=$sid&duration=$dur&start=$encoded"
                    )
                }
            }
        }.distinct().filter { it != primaryUrl }
    }
}
