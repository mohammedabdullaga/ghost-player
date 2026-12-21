package com.eliteprime.app.player.sync

/**
 * Pure-Kotlin bounding box (in bitmap pixel coordinates) so [MatchClockParser] stays
 * 100% JVM unit-testable without Android framework mocks.
 */
data class OcrBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

/**
 * Represents a single OCR text fragment (line or element) returned by ML Kit.
 */
data class OcrTextFragment(
    val text: String,
    val bounds: OcrBounds? = null
)

/**
 * A parsed football match clock reading extracted from a scoreboard region.
 */
data class ParsedMatchClock(
    val totalSeconds: Int,
    val displayText: String,
    val bounds: OcrBounds? = null,
    val isAddedTime: Boolean = false
)

/**
 * Parses football broadcast scoreboard clocks (MM:SS, 45+2:15, 90:00 + 02:15, MM'SS, Arabic digits, etc.)
 * from ML Kit OCR fragments while rejecting wall clocks (HH:MM:SS, AM/PM) and scores.
 */
object MatchClockParser {

    // Rejects wall-clock formats like 22:45:12 or 14:30 PM
    private val WALL_CLOCK_REGEX = Regex("""\d{1,2}\s*[:;.]\s*\d{2}\s*[:;.]\s*\d{2}""")
    private val AM_PM_REGEX = Regex("""\b(AM|PM)\b""", RegexOption.IGNORE_CASE)

    // Collapse spaces around clock separators (e.g. "34 : 15" -> "34:15", "90 + 02 : 15" -> "90+02:15")
    private val SPACED_SEP_REGEX = Regex("""([0-9OoDQIl|SsBZz]+)\s*([:;.∶·'’`,–\-])\s*([0-9OoDQIl|SsBZz]{2})(?!\d)""")
    private val SPACED_PLUS_REGEX = Regex("""(\d{2,3})\s*\+\s*(\d{1,2})""")

    // Combined stoppage format: e.g. 45+2:15 or 90+03:42
    private val COMBINED_STOPPAGE_REGEX =
        Regex("""(?:^|[^\d])(45|90|105|120)\s*\+\s*(\d{1,2})\s*[:;.∶·'’`,–\-]\s*([0-5]\d)(?:$|[^\d])""")

    // Standard match clock: e.g. 04:08, 34:15, 92:40, 118:05, 34'15, 34-15 (allowing common OCR separators)
    private val STANDARD_CLOCK_REGEX =
        Regex("""(?:^|[^\d])(\+?\d{1,3})\s*[:;.∶·'’`,–\-]\s*([0-5]\d)(?:$|[^\d])""")

    private val HALF_BOUNDARY_SECONDS = setOf(45 * 60, 90 * 60, 105 * 60, 120 * 60)

    /**
     * Scans all OCR fragments from a cropped scoreboard image and returns the best match clock.
     * Supports standard `MM:SS`, `MM'SS`, Arabic-Indic digits, combined stoppage `45+2:15`,
     * and split stoppage (`45:00` + `+02:15`).
     */
    fun parseBestClock(fragments: List<OcrTextFragment>): ParsedMatchClock? {
        if (fragments.isEmpty()) return null

        val standardCandidates = mutableListOf<ParsedMatchClock>()
        val plusAddedCandidates = mutableListOf<ParsedMatchClock>()
        var combinedStoppage: ParsedMatchClock? = null

        for (fragment in fragments) {
            val raw = fragment.text.trim()
            if (raw.isEmpty()) continue
            if (AM_PM_REGEX.containsMatchIn(raw)) continue

            val normalized = normalizeClockToken(raw)
            if (WALL_CLOCK_REGEX.containsMatchIn(normalized)) continue

            // 1. Check combined stoppage format first (e.g. 45+2:15)
            val stoppageMatch = COMBINED_STOPPAGE_REGEX.find(normalized)
            if (stoppageMatch != null) {
                val baseMin = stoppageMatch.groupValues[1].toIntOrNull()
                val addedMin = stoppageMatch.groupValues[2].toIntOrNull()
                val sec = stoppageMatch.groupValues[3].toIntOrNull()
                if (baseMin != null && addedMin != null && sec != null && addedMin in 0..25 && sec in 0..59) {
                    val total = (baseMin + addedMin) * 60 + sec
                    val display = "%d+%02d:%02d".format(java.util.Locale.US, baseMin, addedMin, sec)
                    combinedStoppage = ParsedMatchClock(
                        totalSeconds = total,
                        displayText = display,
                        bounds = fragment.bounds,
                        isAddedTime = true
                    )
                    continue
                }
            }

            // 2. Check standard MM:SS (or +MM:SS added time sub-clock)
            for (match in STANDARD_CLOCK_REGEX.findAll(normalized)) {
                val rawMin = match.groupValues[1]
                val isExplicitPlus = rawMin.startsWith("+")
                val min = rawMin.removePrefix("+").toIntOrNull() ?: continue
                val sec = match.groupValues[2].toIntOrNull() ?: continue
                if (min !in 0..129 || sec !in 0..59) continue

                val total = min * 60 + sec
                val display = "%02d:%02d".format(java.util.Locale.US, min, sec)
                val parsed = ParsedMatchClock(
                    totalSeconds = total,
                    displayText = if (isExplicitPlus) "+$display" else display,
                    bounds = fragment.bounds,
                    isAddedTime = isExplicitPlus
                )
                if (isExplicitPlus && min <= 25) {
                    plusAddedCandidates.add(parsed)
                } else {
                    standardCandidates.add(parsed)
                }
            }
        }

        // Combined stoppage like "90+03:42" is unambiguous and highest priority
        if (combinedStoppage != null) return combinedStoppage

        // Check split stoppage: e.g. scoreboard shows "45:00" / "90:00" AND a ticking "+02:15" (or "02:15")
        val baseStoppage = standardCandidates.firstOrNull { it.totalSeconds in HALF_BOUNDARY_SECONDS }
        if (baseStoppage != null) {
            val tickingAdded = plusAddedCandidates.firstOrNull()
                ?: standardCandidates.firstOrNull { it !== baseStoppage && it.totalSeconds in 1..(25 * 60) }
            if (tickingAdded != null) {
                val baseMin = baseStoppage.totalSeconds / 60
                val addedMin = tickingAdded.totalSeconds / 60
                val addedSec = tickingAdded.totalSeconds % 60
                return ParsedMatchClock(
                    totalSeconds = baseStoppage.totalSeconds + tickingAdded.totalSeconds,
                    displayText = "%d+%02d:%02d".format(java.util.Locale.US, baseMin, addedMin, addedSec),
                    bounds = tickingAdded.bounds ?: baseStoppage.bounds,
                    isAddedTime = true
                )
            }
        }

        // Prefer standard match clocks over standalone "+MM:SS"
        return standardCandidates.firstOrNull() ?: plusAddedCandidates.firstOrNull()
    }

    /**
     * Normalizes Arabic-Indic digits, spaced clock separators (`34 : 15` -> `34:15`), and common
     * OCR misreads around clock separators (`O4:l5` -> `04:15`, `34'12` -> `34:12`)
     * without corrupting surrounding team names.
     */
    internal fun normalizeClockToken(text: String): String {
        val asciiDigits = convertLocalizedDigits(text)
        val joinedSeparators = SPACED_SEP_REGEX.replace(asciiDigits) { m ->
            "${m.groupValues[1]}:${m.groupValues[3]}"
        }
        val joinedPlus = SPACED_PLUS_REGEX.replace(joinedSeparators) { m ->
            "${m.groupValues[1]}+${m.groupValues[2]}"
        }

        // Apply digit-lookalike substitution only inside tokens containing a clock separator
        return joinedPlus.split(Regex("""\s+""")).joinToString(" ") { token ->
            val looksLikeClock = token.any {
                it == ':' || it == ';' || it == '.' || it == '∶' || it == '·' ||
                    it == '\'' || it == '’' || it == '`' || it == ',' || it == '-' || it == '–'
            } && token.count { it.isDigit() || it in "OoDQIl|SsBZz" } >= 3 && token.any { it.isDigit() }
            if (!looksLikeClock) {
                token
            } else {
                val sb = StringBuilder(token.length)
                for (ch in token) {
                    sb.append(
                        when (ch) {
                            'O', 'o', 'D', 'Q' -> '0'
                            'I', 'l', '|' -> '1'
                            'S', 's' -> '5'
                            'B' -> '8'
                            'Z', 'z' -> '2'
                            '·', '∶', '\'', '’', '`', ',', '-', '–' -> ':'
                            else -> ch
                        }
                    )
                }
                sb.toString()
            }
        }
    }

    private fun convertLocalizedDigits(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in '０'..'９' -> sb.append(('0'.code + (ch.code - '０'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val min = safe / 60
        val sec = safe % 60
        return "%02d:%02d".format(java.util.Locale.US, min, sec)
    }
}
