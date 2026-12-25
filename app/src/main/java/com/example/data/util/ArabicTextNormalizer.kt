package com.example.data.util

import kotlin.math.max
import kotlin.math.min

/**
 * Arabic & English text normalization and fuzzy matching helper for the
 * Workshop Alias Dictionary (قاموس أسماء الورشات).
 */
object ArabicTextNormalizer {
    private val TASHKEEL_REGEX = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06DC\\u06DF-\\u06E8\\u06EA-\\u06ED\\u0640]")
    private val PUNCT_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val WORKSHOP_PREFIXES = listOf("ورشة", "ورشه", "معمل", "كراج", "محل", "مؤسسة", "موسسه", "شركة", "شركه", "workshop", "garage")

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun normalize(input: String): String {
        var s = normalizeDigits(input.trim().lowercase())
        s = TASHKEEL_REGEX.replace(s, "")
        s = s.replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ٱ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
        s = PUNCT_REGEX.replace(s, " ")
        s = MULTI_SPACE_REGEX.replace(s, " ").trim()
        return s
    }

    /**
     * Normalized core name with generic workshop prefixes stripped for stronger
     * fuzzy matching across spelling variations like "ورشة أبو أحمد" vs "ابو احمد".
     */
    fun normalizeCore(input: String): String {
        val tokens = normalize(input).split(" ").filter { it.isNotBlank() }
        val filtered = tokens.filterNot { it in WORKSHOP_PREFIXES }
        return (if (filtered.isNotEmpty()) filtered else tokens).joinToString(" ")
    }

    /**
     * Sanitizes a workshop name for safe directory creation under /Workshops/{Workshop_Name}/images/
     */
    fun sanitizeFolderName(name: String): String {
        val cleaned = normalizeDigits(name.trim())
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .replace(MULTI_SPACE_REGEX, "_")
            .trim('_', '.', ' ')
        return cleaned.ifBlank { "Unnamed_Workshop" }.take(48)
    }

    /**
     * Sanitizes a sheet name for Excel (.xlsx): max 31 chars, no []:*?/\
     */
    fun sanitizeExcelSheetName(name: String, fallbackIndex: Int): String {
        val cleaned = name.trim()
            .replace(Regex("[\\\\/?*\\[\\]:]"), "_")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        val base = cleaned.ifBlank { "Workshop_$fallbackIndex" }
        return if (base.length > 31) base.substring(0, 31).trim() else base
    }

    /**
     * Similarity score in 0..100 using normalized Levenshtein distance.
     */
    fun similarityScore(a: String, b: String): Int {
        val fullA = normalize(a)
        val fullB = normalize(b)
        if (fullA.isEmpty() || fullB.isEmpty()) return 0
        if (fullA == fullB) return 100

        val coreA = normalizeCore(a)
        val coreB = normalizeCore(b)
        if (coreA.isNotEmpty() && coreA == coreB) return 96

        val fullSim = ratioFromDistance(fullA, fullB)
        val coreSim = if (coreA.isNotEmpty() && coreB.isNotEmpty()) {
            ratioFromDistance(coreA, coreB)
        } else {
            0
        }
        val containmentBonus = if (
            coreA.length >= 3 && coreB.length >= 3 &&
            (coreA.contains(coreB) || coreB.contains(coreA))
        ) {
            85
        } else {
            0
        }
        return max(fullSim, max(coreSim, containmentBonus)).coerceIn(0, 100)
    }

    private fun ratioFromDistance(s1: String, s2: String): Int {
        val dist = levenshteinDistance(s1, s2)
        val maxLen = max(s1.length, s2.length)
        if (maxLen == 0) return 100
        return (((maxLen - dist).toDouble() / maxLen.toDouble()) * 100.0).toInt()
    }

    private fun levenshteinDistance(s1: String, s2: String): Int {
        val m = s1.length
        val n = s2.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    /**
     * Parses handwritten Arabic ledger quantity notation such as:
     * "عـــ 5", "عـــ١٢", "عـ 3", "ع/4", "ع:7", "عدد 6"
     * Returns Pair(cleanedDescription, extractedQuantity) if found, or null otherwise.
     */
    fun parseAinQuantityNotation(rawLine: String): Pair<String, String>? {
        val normalizedNums = normalizeDigits(rawLine)
        val regex = Regex("(?:^|\\s)(?:ع[ـ\\-/:\\s]+|عدد[\\s:]+)(\\d+(?:\\.\\d+)?)(?:\\s|$)")
        val match = regex.find(normalizedNums) ?: return null
        val qty = match.groupValues[1]
        val cleaned = normalizedNums.removeRange(match.range)
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return cleaned.ifBlank { rawLine.trim() } to qty
    }

    /**
     * Detects and strips a bare stretched `عـــ` / `عـ` / `عدد` at the end of a line
     * when no quantity number was written above or next to it.
     * Returns Pair(cleanedDescription, foundBareAin).
     */
    fun stripTrailingBareAin(rawLine: String): Pair<String, Boolean> {
        val bareAinRegex = Regex("(?:\\s+|^)(?:ع[ـ\\-/:]+|عدد[\\s:]*|ع)\\s*$")
        val match = bareAinRegex.find(rawLine.trim()) ?: return rawLine.trim() to false
        val cleaned = rawLine.trim().removeRange(match.range)
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return cleaned.ifBlank { rawLine.trim() } to true
    }
}
