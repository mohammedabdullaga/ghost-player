package com.eliteprime.app.util

import io.objectbox.Property
import io.objectbox.query.QueryBuilder.StringOrder
import io.objectbox.query.QueryCondition
import java.text.Normalizer
import java.util.Locale

/**
 * Shared Arabic & Latin text normalization and intelligent search matching utility.
 *
 * Ensures that orthographic variations in Arabic (e.g. `الأرض` vs `الارض`, `الطيبة` vs `الطيبه`,
 * `علي` vs `على`, diacritics/tashkeel, tatweel, Arabic-Indic numerals) and Latin/Turkish accents
 * (e.g. `Yeraltı` vs `Yeralti`, `Çukur` vs `Cukur`, `Spider-Man` vs `Spider Man`) match
 * consistently across Global Search, Movies, Series, Live TV, Catch-Up, and Trending Now.
 */
object SearchTextNormalizer {

    private val COMBINING_MARKS_REGEX = Regex("""\p{Mn}+""")

    private val LEADING_IPTV_PREFIX_REGEX = Regex(
        """^\s*(?:[A-Z](?:\s+[-–—]\s+|\s*[:|/]\s*)|(?:[A-Z]{2,3}\d?|[A-Z]{2}\s+[A-Z]{2}|SHAHID|NETFLIX|OSN|WATCHIT|WATCH\s*IT|STARZPLAY|STARZ|APPLE\s*TV|APPLE|PRIME|DISNEY\+?|MBC|ROTANA|ARABIC|TURKISH|INDIAN|KOREAN|ANIME|KIDS|RAMADAN|EGYPT|EGYPTIAN|GULF|SYRIAN|LEBANESE|ENG|ARA|TRK|IND|TOP\s*\d+|BEST|NEW\s*RELEASE|4K|UHD|FHD|HD|SD|VIP|رمضان(?:\s*\d{4})?)\s*[-–—:|/]\s*)+""",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_NOISE_SUFFIX_REGEX = Regex(
        """(?:\s*[-–—:|/]\s*(?:مترجم|مدبلج|حصري|حصريا|كامل|جديد|عربي|تركي|هندي|اجنبي|أجنبي|4K|UHD|FHD|HD|SD|HEVC|H264|H265|1080P|720P|2160P|SUB|DUB|DUBBED|SUBBED|MULTI|CAM|TS|VIP|AR|EN|TR|FR))+\s*$""",
        RegexOption.IGNORE_CASE
    )

    data class PreparedQuery(
        val rawTrimmed: String,
        val normalized: String,
        val compact: String,
        val tokens: List<String>
    ) {
        val isEmpty: Boolean get() = normalized.isEmpty()
    }

    /**
     * Folds Arabic orthographic variants (`أ إ آ ٱ` -> `ا`, `ة ہ ھ` -> `ه`, `ى ئ ی` -> `ي`,
     * `ؤ` -> `و`, `ک` -> `ك`), removes Arabic diacritics/tashkeel & tatweel, folds Turkish
     * dotless/dotted `ı`/`İ` -> `i`, converts Arabic-Indic/Persian numerals to ASCII `0-9`,
     * strips Latin combining diacritics, and lowercases with [Locale.ROOT].
     */
    fun normalize(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        var needsUnicodeDecompose = false
        for (i in 0 until input.length) {
            val ch = input[i]
            when (ch) {
                '\u0640' -> continue // Tatweel / Kashida
                in '\u0610'..'\u061A',
                in '\u064B'..'\u065F',
                '\u0670',
                in '\u06D6'..'\u06ED' -> continue // Arabic diacritics / tashkeel
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة', 'ہ', 'ھ' -> sb.append('ه')
                'ى', 'ئ', 'ی' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                'ک' -> sb.append('ك')
                'ı', 'İ' -> sb.append('i') // Turkish dotless/dotted I
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                in 'A'..'Z' -> sb.append((ch.code + 32).toChar())
                else -> {
                    if (ch.code > 0x7F &&
                        ch !in '\u0600'..'\u06FF' &&
                        ch !in '\u0750'..'\u077F' &&
                        ch !in '\uFB50'..'\uFDFF' &&
                        ch !in '\uFE70'..'\uFEFF'
                    ) {
                        needsUnicodeDecompose = true
                    }
                    sb.append(ch)
                }
            }
        }
        val base = sb.toString()
        if (!needsUnicodeDecompose) return base
        val decomposed = Normalizer.normalize(base, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX.replace(decomposed, "").lowercase(Locale.ROOT)
    }

    /**
     * Normalizes [input] and collapses all non-letter/non-digit punctuation and separators
     * into single spaces, trimmed. Implemented as an allocation-light pass for fast catalog scans.
     */
    fun normalizeForSearch(input: String): String {
        if (input.isEmpty()) return ""
        val normalized = normalize(input)
        val out = StringBuilder(normalized.length)
        var lastWasSpace = true
        for (i in 0 until normalized.length) {
            val ch = normalized[i]
            if (Character.isLetterOrDigit(ch)) {
                out.append(ch)
                lastWasSpace = false
            } else if (!lastWasSpace) {
                out.append(' ')
                lastWasSpace = true
            }
        }
        if (out.isNotEmpty() && out[out.length - 1] == ' ') {
            out.setLength(out.length - 1)
        }
        return out.toString()
    }

    fun prepareQuery(rawQuery: String): PreparedQuery {
        val trimmed = rawQuery.trim()
        val normalized = normalizeForSearch(trimmed)
        if (normalized.isEmpty()) {
            return PreparedQuery(trimmed, "", "", emptyList())
        }
        val compact = normalized.replace(" ", "")
        val tokens = normalized.split(' ').filter { it.isNotEmpty() }
        return PreparedQuery(trimmed, normalized, compact, tokens)
    }

    /**
     * Returns true if [targetName] matches [preparedQuery] under Arabic/Latin normalization:
     *  1. Normalized phrase substring match (e.g. `"تحت الارض"` matches `"تحت الأرض - مترجم"`), OR
     *  2. Space-insensitive compact match for queries >= 3 chars (e.g. `"ابوجبل"` <-> `"أبو جبل"`), OR
     *  3. Multi-word token match where every query token appears in the normalized target
     *     (e.g. `"تحت مترجم"` matches `"تحت الأرض - مترجم"`).
     */
    fun matchesQuery(targetName: String, preparedQuery: PreparedQuery): Boolean {
        if (preparedQuery.isEmpty) return true
        val normTarget = normalizeForSearch(targetName)
        if (normTarget.isEmpty()) return false
        if (normTarget.contains(preparedQuery.normalized)) return true
        if (preparedQuery.compact.length >= 3 &&
            containsIgnoringSpaces(normTarget, preparedQuery.compact)
        ) {
            return true
        }
        if (preparedQuery.tokens.size > 1 &&
            preparedQuery.tokens.all { token -> normTarget.contains(token) }
        ) {
            return true
        }
        return false
    }

    fun matchesQuery(targetName: String, rawQuery: String): Boolean =
        matchesQuery(targetName, prepareQuery(rawQuery))

    /**
     * Extracts the meaningful title portion of an IPTV stream name by stripping leading server
     * tags (`AR - `, `S - `, `SHAHID - `) and trailing wrapper suffixes (` - مترجم`, ` - 4K`).
     * Unlike `substringAfterLast(" - ")`, this preserves `"تحت الأرض"` in `"تحت الأرض - مترجم"`.
     */
    fun extractSearchableTitle(rawName: String): String {
        var cleaned = rawName.trim()
        cleaned = LEADING_IPTV_PREFIX_REGEX.replace(cleaned, "").trim()
        cleaned = TRAILING_NOISE_SUFFIX_REGEX.replace(cleaned, "").trim()
        return cleaned.ifEmpty { rawName.trim() }
    }

    /**
     * Computes a relevance score for [targetName] against [preparedQuery] (0 = no match).
     * Callers scanning large catalogs can pre-filter with [matchesQuery] before scoring.
     */
    fun scoreSearchMatch(targetName: String, preparedQuery: PreparedQuery): Int {
        if (preparedQuery.isEmpty) return 0
        val cleanedTitle = extractSearchableTitle(targetName)
        val normCleaned = normalizeForSearch(cleanedTitle)
        val q = preparedQuery.normalized

        if (normCleaned.startsWith(q)) return 100
        if (normCleaned.contains(" $q")) return 75
        if (normCleaned.contains(q)) return 55
        if (preparedQuery.compact.length >= 3 &&
            containsIgnoringSpaces(normCleaned, preparedQuery.compact)
        ) {
            return 40
        }
        if (preparedQuery.tokens.size > 1 &&
            preparedQuery.tokens.all { normCleaned.contains(it) }
        ) {
            return 30
        }

        val normFull = normalizeForSearch(targetName)
        if (normFull.contains(q)) return 15
        if (preparedQuery.compact.length >= 3 &&
            containsIgnoringSpaces(normFull, preparedQuery.compact)
        ) {
            return 12
        }
        if (preparedQuery.tokens.size > 1 &&
            preparedQuery.tokens.all { normFull.contains(it) }
        ) {
            return 10
        }
        return 0
    }

    /**
     * Expands a single normalized search token into a compact set (<= [maxVariants]) of
     * orthographic variants suitable for an ObjectBox C++ `contains(...).or(...)` query.
     *
     * Examples:
     *  - `"الارض"` -> `["الارض", "الأرض", "الإرض", "الآرض"]`
     *  - `"الطيبه"` -> `["الطيبه", "الطيبة"]`
     *  - `"ليلي"` -> `["ليلي", "ليلى", "ليلئ"]`
     *  - `"3"` -> `["3", "٣"]`
     *  - `"yeralti"` -> `["yeralti", "yeraltı"]`
     *
     * When a long Arabic word would exceed [maxVariants], automatically selects the longest
     * contiguous anchor substring within the budget so ObjectBox C++ pre-filtering stays
     * fast and memory-free while in-memory [matchesQuery] verifies the full token.
     */
    fun expandTokenForDbQuery(token: String, maxVariants: Int = 12): List<String> {
        if (token.isEmpty()) return emptyList()

        // Pure short digit token: match both ASCII ("3") and Arabic-Indic ("٣")
        if (token.length <= 4 && token.all { it in '0'..'9' }) {
            val arabicDigits = buildString(token.length) {
                for (ch in token) append(('٠'.code + (ch.code - '0'.code)).toChar())
            }
            return listOf(token, arabicDigits)
        }

        val hasArabic = token.any { it in '\u0600'..'\u06FF' }
        if (!hasArabic) {
            val out = LinkedHashSet<String>(3)
            out.add(token)
            if (token.length >= 4) {
                if (token.endsWith('i')) out.add(token.dropLast(1) + 'ı')
                if (token.startsWith('c')) out.add('ç' + token.substring(1))
                if (token.startsWith('s')) out.add('ş' + token.substring(1))
            }
            return out.toList()
        }

        val fullExpanded = expandArabicWordWithinBudget(token, isFullWord = true, maxVariants = maxVariants)
        if (fullExpanded != null) return fullExpanded

        // Fallback for words with many variable Arabic letters: pick the longest contiguous
        // anchor substring whose variant count fits in <= 8 C++ OR clauses.
        val anchorBudget = minOf(8, maxVariants)
        var bestAnchor: List<String>? = null
        var bestLen = 0
        var bestVariantCount = Int.MAX_VALUE
        for (start in token.indices) {
            for (end in token.length downTo start + 2) {
                val len = end - start
                if (len < bestLen) break
                val sub = token.substring(start, end)
                if (sub == "ال") continue
                val expanded = expandArabicWordWithinBudget(
                    word = sub,
                    isFullWord = (start == 0 && end == token.length),
                    maxVariants = anchorBudget,
                    keepWordEndFlag = (end == token.length),
                    keepLeadingAlFlag = (start == 0)
                )
                if (expanded != null &&
                    (len > bestLen || (len == bestLen && expanded.size < bestVariantCount))
                ) {
                    bestLen = len
                    bestVariantCount = expanded.size
                    bestAnchor = expanded
                }
            }
        }
        return bestAnchor ?: listOf(token)
    }

    private fun expandArabicWordWithinBudget(
        word: String,
        isFullWord: Boolean,
        maxVariants: Int,
        keepWordEndFlag: Boolean = isFullWord,
        keepLeadingAlFlag: Boolean = isFullWord
    ): List<String>? {
        val len = word.length
        if (len == 0) return emptyList()

        // First pass: estimate product without 'و' -> 'ؤ'
        val options = Array(len) { idx ->
            val ch = word[idx]
            when {
                ch == 'ا' -> {
                    if (keepLeadingAlFlag && idx == 0 && len >= 4 && word[1] == 'ل') {
                        charArrayOf('ا')
                    } else {
                        charArrayOf('ا', 'أ', 'إ', 'آ')
                    }
                }
                ch == 'ه' && keepWordEndFlag && idx == len - 1 && len >= 2 -> charArrayOf('ه', 'ة')
                ch == 'ي' -> {
                    if (keepWordEndFlag && idx == len - 1 && len >= 2) charArrayOf('ي', 'ى', 'ئ')
                    else charArrayOf('ي', 'ئ')
                }
                else -> charArrayOf(ch)
            }
        }

        var product = 1
        for (arr in options) {
            product *= arr.size
            if (product > maxVariants) return null
        }

        // Opportunistically expand 'و' -> 'ؤ' if budget allows
        for (idx in 0 until len) {
            if (word[idx] == 'و' && product * 2 <= maxVariants) {
                options[idx] = charArrayOf('و', 'ؤ')
                product *= 2
            }
        }

        var results = ArrayList<StringBuilder>(product).apply { add(StringBuilder(len)) }
        for (arr in options) {
            if (arr.size == 1) {
                val c = arr[0]
                for (sb in results) sb.append(c)
            } else {
                val next = ArrayList<StringBuilder>(results.size * arr.size)
                for (sb in results) {
                    for (c in arr) {
                        next.add(StringBuilder(sb).append(c))
                    }
                }
                results = next
            }
        }
        return results.map { it.toString() }
    }

    private val ARABIC_COMPOUND_PREFIXES = listOf("ابو", "عبد", "بنت", "ابن")

    /**
     * Builds a native ObjectBox C++ [QueryCondition] matching [preparedQuery] across Arabic
     * orthographic variants, Arabic-Indic digits, and multi-word tokens without loading the
     * entire table into Java heap.
     */
    fun <T> buildObjectBoxNameCondition(
        nameProperty: Property<T>,
        preparedQuery: PreparedQuery
    ): QueryCondition<T>? {
        if (preparedQuery.isEmpty) return null

        fun buildTokensAndCondition(tokens: List<String>): QueryCondition<T>? {
            var combined: QueryCondition<T>? = null
            for (token in tokens.take(6)) {
                val variants = expandTokenForDbQuery(token)
                var tokenCond: QueryCondition<T>? = null
                for (variant in variants) {
                    val c = nameProperty.contains(variant, StringOrder.CASE_INSENSITIVE)
                    tokenCond = if (tokenCond == null) c else tokenCond.or(c)
                }
                if (tokenCond != null) {
                    combined = if (combined == null) tokenCond else combined.and(tokenCond)
                }
            }
            return combined
        }

        var rootCondition = buildTokensAndCondition(preparedQuery.tokens) ?: return null

        // Single-word compound Arabic queries (e.g. "ابوجبل" -> also match "أبو جبل")
        if (preparedQuery.tokens.size == 1) {
            val single = preparedQuery.tokens[0]
            if (single.length >= 5 && single.any { it in '\u0600'..'\u06FF' }) {
                val matchedPrefix = ARABIC_COMPOUND_PREFIXES.firstOrNull {
                    single.startsWith(it) && single.length - it.length >= 2
                }
                if (matchedPrefix != null) {
                    val rest = single.substring(matchedPrefix.length)
                    buildTokensAndCondition(listOf(matchedPrefix, rest))?.let { splitCond ->
                        rootCondition = rootCondition.or(splitCond)
                    }
                }
            }
            // If user typed raw accented Latin text (e.g. "Café", "Çukur"), also check raw form
            if (preparedQuery.rawTrimmed.isNotEmpty() &&
                !preparedQuery.rawTrimmed.equals(single, ignoreCase = true)
            ) {
                rootCondition = rootCondition.or(
                    nameProperty.contains(preparedQuery.rawTrimmed, StringOrder.CASE_INSENSITIVE)
                )
            }
        }

        return rootCondition
    }

    private fun containsIgnoringSpaces(haystack: String, needleNoSpaces: String): Boolean {
        val nLen = needleNoSpaces.length
        if (nLen == 0) return true
        val hLen = haystack.length
        val firstChar = needleNoSpaces[0]
        for (start in 0 until hLen) {
            if (haystack[start] != firstChar) continue
            var hi = start + 1
            var ni = 1
            while (ni < nLen && hi < hLen) {
                val hc = haystack[hi]
                if (hc == ' ') {
                    hi++
                } else if (hc == needleNoSpaces[ni]) {
                    hi++
                    ni++
                } else {
                    break
                }
            }
            if (ni == nLen) return true
        }
        return false
    }
}
