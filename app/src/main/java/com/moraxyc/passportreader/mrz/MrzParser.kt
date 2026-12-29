package com.moraxyc.passportreader.mrz

import java.time.DateTimeException
import java.time.LocalDate

internal data class MrzAccessKey(
    val documentNumber: String,
    val dateOfBirth: LocalDate,
    val dateOfExpiry: LocalDate,
)

internal data class MrzTextFragment(
    val text: String,
    val left: Int,
    val top: Int,
    val bottom: Int,
)

// Letters whose ICAO 9303 check-digit values collide mod 10 with digits (e.g. Z=35 vs 5, G=16 vs 6).
private val MOD10_DIGIT_COLLIDERS = setOf('Z', 'G', 'Q', 'S', 'I', 'B', 'K', 'U')

// Characters ML Kit's generic Latin model commonly misreads in '<' filler runs (googlesamples/mlkit#354).
private val FILLER_LOOKALIKES = setOf('<', 'K', 'C', 'S', 'E', 'L', 'X')

internal fun hasSuspiciousMod10Letter(documentNumber: String): Boolean {
    var seenDigit = false
    for (c in documentNumber) {
        if (c in '0'..'9') {
            seenDigit = true
        } else if (seenDigit && c in MOD10_DIGIT_COLLIDERS) {
            return true
        }
    }
    return false
}

/**
 * Multi-frame consensus for live MRZ scanning:
 * - Normal keys lock on 2 matching frames (~60-100 ms with ML Kit).
 * - Keys containing a mod-10 digit-collider letter inside the numeric body require
 *   3 uncontested matching frames to guard against transient single-frame collisions.
 */
internal class MrzConsensus(
    private val windowMs: Long = 2_000L,
    private val normalHitsRequired: Int = 2,
    private val suspiciousHitsRequired: Int = 3,
) {
    private data class Observation(
        val key: MrzAccessKey,
        val timestampMs: Long,
    )

    private val recent = ArrayDeque<Observation>()

    @Synchronized
    fun record(key: MrzAccessKey, nowMs: Long): MrzAccessKey? {
        prune(nowMs)
        recent.addLast(Observation(key, nowMs))
        while (recent.size > 6) {
            recent.removeFirst()
        }

        val matching = recent.count { it.key == key }
        val hasConflict = recent.any { it.key != key }
        val required = if (hasSuspiciousMod10Letter(key.documentNumber) || hasConflict) {
            suspiciousHitsRequired
        } else {
            normalHitsRequired
        }
        return if (matching >= required) key else null
    }

    @Synchronized
    fun hasPending(nowMs: Long): Boolean {
        prune(nowMs)
        return recent.isNotEmpty()
    }

    @Synchronized
    fun reset() {
        recent.clear()
    }

    private fun prune(nowMs: Long) {
        while (recent.isNotEmpty() && nowMs - recent.first().timestampMs > windowMs) {
            recent.removeFirst()
        }
    }
}

internal object MrzParser {
    private const val TD3_LINE_LENGTH = 44
    private const val MIN_COLLAPSED_FILLER_LINE_LENGTH = 36
    private const val MAX_WINDOW_LINE_LENGTH = 52
    private val CHECK_WEIGHTS = intArrayOf(7, 3, 1)

    // Confusions restricted to positions where only digits are legal by ICAO 9303.
    private val LETTER_TO_DIGIT = mapOf(
        'O' to '0',
        'D' to '0',
        'Q' to '0',
        'I' to '1',
        'L' to '1',
        'Z' to '2',
        'S' to '5',
        'G' to '6',
        'B' to '8',
    )

    private val DIGIT_TO_LETTER = mapOf(
        '0' to 'O',
        '1' to 'I',
        '2' to 'Z',
        '5' to 'S',
        '6' to 'G',
        '8' to 'B',
    )

    private val DOC_NUMBER_CONFUSIONS = mapOf(
        'O' to charArrayOf('0'),
        '0' to charArrayOf('O'),
        'D' to charArrayOf('0'),
        'Q' to charArrayOf('0'),
        'I' to charArrayOf('1'),
        '1' to charArrayOf('I'),
        'L' to charArrayOf('1'),
        'Z' to charArrayOf('2'),
        '2' to charArrayOf('Z'),
        'S' to charArrayOf('5'),
        '5' to charArrayOf('S'),
        'B' to charArrayOf('8'),
        '8' to charArrayOf('B'),
    )

    /**
     * Merges horizontally split OCR line fragments sharing the same visual row.
     */
    fun assembleLines(fragments: List<MrzTextFragment>): String {
        if (fragments.isEmpty()) return ""
        val sorted = fragments.sortedBy { (it.top + it.bottom) / 2 }
        val rows = mutableListOf<MutableList<MrzTextFragment>>()
        for (fragment in sorted) {
            val centerY = (fragment.top + fragment.bottom) / 2f
            val height = (fragment.bottom - fragment.top).coerceAtLeast(1)
            val row = rows.lastOrNull()
            if (row != null) {
                val rowCenterY = row.map { (it.top + it.bottom) / 2f }.average().toFloat()
                val rowHeight = row.map { (it.bottom - it.top).coerceAtLeast(1) }.average().toFloat()
                if (kotlin.math.abs(centerY - rowCenterY) <= maxOf(height.toFloat(), rowHeight) * 0.6f) {
                    row.add(fragment)
                    continue
                }
            }
            rows.add(mutableListOf(fragment))
        }
        return rows.joinToString("\n") { row ->
            row.sortedBy { it.left }.joinToString("") { it.text }
        }
    }

    fun parseTd3(rawText: String, referenceDate: LocalDate = LocalDate.now()): MrzAccessKey? {
        val lines = rawText
            .lineSequence()
            .map(::normalizeLine)
            .filter { it.length >= MIN_COLLAPSED_FILLER_LINE_LENGTH }
            .toList()

        // Try exact-length lines first, preferring later lines where TD3 line 2 sits.
        for (line in lines.asReversed()) {
            if (line.length == TD3_LINE_LENGTH) {
                parseTd3Line2(line, referenceDate)?.let { return it }
            }
        }
        for (line in lines.asReversed()) {
            if (line.length in (TD3_LINE_LENGTH + 1)..MAX_WINDOW_LINE_LENGTH) {
                for (offset in 0..(line.length - TD3_LINE_LENGTH)) {
                    val window = line.substring(offset, offset + TD3_LINE_LENGTH)
                    parseTd3Line2(window, referenceDate)?.let { return it }
                }
            }
        }
        // ML Kit often collapses or expands long '<<<<<<<<<<<<<<<' empty-optional runs
        // into 36-48 chars. Reconstruct canonical 15-'<' filler and require all 4 check digits.
        for (line in lines.asReversed()) {
            if (line.length in MIN_COLLAPSED_FILLER_LINE_LENGTH..MAX_WINDOW_LINE_LENGTH && line.length != TD3_LINE_LENGTH) {
                tryNormalizeEmptyOptionalLength(line)?.let { candidate ->
                    parseTd3Line2(candidate, referenceDate)?.let { return it }
                }
            }
        }
        return null
    }

    internal fun parseTd3Line2(line: String, referenceDate: LocalDate = LocalDate.now()): MrzAccessKey? {
        if (line.length != TD3_LINE_LENGTH) return null
        val chars = line.toCharArray()

        // Normalize pure-letter nationality [10..12].
        for (i in 10..12) {
            chars[i] = DIGIT_TO_LETTER[chars[i]] ?: chars[i]
        }
        if (chars[10] !in 'A'..'Z' || chars[11] !in "ABCDEFGHIJKLMNOPQRSTUVWXYZ<" || chars[12] !in "ABCDEFGHIJKLMNOPQRSTUVWXYZ<") {
            return null
        }

        // Normalize pure-digit DOB [13..19] and DOE [21..27], plus composite check digit [43].
        for (i in 13..19) chars[i] = LETTER_TO_DIGIT[chars[i]] ?: chars[i]
        for (i in 21..27) chars[i] = LETTER_TO_DIGIT[chars[i]] ?: chars[i]
        chars[43] = LETTER_TO_DIGIT[chars[43]] ?: chars[43]
        val rawOptionalCheck = chars[42]
        if (chars[42] != '<') {
            chars[42] = LETTER_TO_DIGIT[chars[42]] ?: chars[42]
        }

        // Sex [20] must be M, F, or <.
        if (chars[20] != 'M' && chars[20] != 'F' && chars[20] != '<') return null

        val dobRaw = String(chars, 13, 6)
        val dobCheck = chars[19]
        if (!dobRaw.all { it in '0'..'9' } || !matchesCheckDigit(dobRaw, dobCheck)) return null

        val doeRaw = String(chars, 21, 6)
        val doeCheck = chars[27]
        if (!doeRaw.all { it in '0'..'9' } || !matchesCheckDigit(doeRaw, doeCheck)) return null

        val birthDate = resolveBirthDate(dobRaw, referenceDate) ?: return null
        val expiryDate = resolveExpiryDate(doeRaw, referenceDate) ?: return null
        if (!expiryDate.isAfter(birthDate)) return null

        // Standard TD3 document number [0..8] with check digit at [9], or extended when [9] == '<'.
        val extended = chars[9] == '<'
        if (!extended) {
            chars[9] = LETTER_TO_DIGIT[chars[9]] ?: chars[9]
            if (chars[9] !in '0'..'9') return null
        }

        val optionalRaw = String(chars, 28, 14)
        val optionalCheck = chars[42]
        if (!extended && !matchesOptionalCheckDigit(optionalRaw, optionalCheck)) {
            // ML Kit frequently misreads empty '<' filler runs (including pos 42) as K/C/S/E.
            // Normalize to '<' only when all 15 tail chars look like empty filler; pos 43 still validates.
            val checkLooksEmpty = optionalCheck == '<' || optionalCheck == '0' || rawOptionalCheck in FILLER_LOOKALIKES
            if (checkLooksEmpty && optionalRaw.all { it in FILLER_LOOKALIKES }) {
                for (i in 28..42) chars[i] = '<'
            } else {
                return null
            }
        }

        val resolvedChars = resolveDocumentNumber(chars, extended) ?: return null
        val documentNumber = extractDocumentNumber(resolvedChars, extended) ?: return null

        return MrzAccessKey(
            documentNumber = documentNumber,
            dateOfBirth = birthDate,
            dateOfExpiry = expiryDate,
        )
    }

    internal fun checkDigit(field: String): Char {
        var sum = 0
        for (i in field.indices) {
            val value = when (val c = field[i]) {
                in '0'..'9' -> c - '0'
                in 'A'..'Z' -> c - 'A' + 10
                '<' -> 0
                else -> return '?'
            }
            sum += value * CHECK_WEIGHTS[i % 3]
        }
        return ('0'.code + (sum % 10)).toChar()
    }

    private fun resolveDocumentNumber(chars: CharArray, extended: Boolean): CharArray? {
        if (matchesDocumentAndComposite(chars, extended)) return chars
        if (extended) return null

        // Only repair a single visual confusion inside [0..8] when the result is unique
        // and satisfies both the document-number check digit and the composite check digit.
        var match: CharArray? = null
        for (i in 0..8) {
            val alts = DOC_NUMBER_CONFUSIONS[chars[i]] ?: continue
            for (alt in alts) {
                val candidate = chars.copyOf()
                candidate[i] = alt
                if (matchesDocumentAndComposite(candidate, extended = false)) {
                    if (match != null) return null
                    match = candidate
                }
            }
        }
        return match
    }

    private fun matchesDocumentAndComposite(chars: CharArray, extended: Boolean): Boolean {
        if (!matchesCompositeCheckDigit(chars)) return false
        if (!extended) {
            return matchesCheckDigit(String(chars, 0, 9), chars[9])
        }
        val optional = String(chars, 28, 14)
        val terminator = optional.indexOf('<')
        if (terminator < 1) return false
        val fullDoc = String(chars, 0, 9) + optional.substring(0, terminator - 1)
        val extCheck = LETTER_TO_DIGIT[optional[terminator - 1]] ?: optional[terminator - 1]
        return matchesCheckDigit(fullDoc, extCheck)
    }

    private fun extractDocumentNumber(chars: CharArray, extended: Boolean): String? {
        val raw = if (!extended) {
            String(chars, 0, 9).trimEnd('<')
        } else {
            val optional = String(chars, 28, 14)
            val terminator = optional.indexOf('<')
            if (terminator < 1) return null
            (String(chars, 0, 9) + optional.substring(0, terminator - 1)).trimEnd('<')
        }
        if (raw.isEmpty() || raw.any { it == '<' }) return null
        return raw
    }

    private fun matchesCheckDigit(field: String, expected: Char): Boolean =
        expected in '0'..'9' && checkDigit(field) == expected

    private fun matchesOptionalCheckDigit(field: String, expected: Char): Boolean {
        if (field.all { it == '<' }) {
            return expected == '<' || expected == '0'
        }
        return matchesCheckDigit(field, expected)
    }

    private fun matchesCompositeCheckDigit(chars: CharArray): Boolean {
        val composite = buildString(39) {
            append(chars, 0, 10)
            append(chars, 13, 7)
            append(chars, 21, 22)
        }
        return matchesCheckDigit(composite, chars[43])
    }

    private fun tryNormalizeEmptyOptionalLength(line: String): String? {
        if (line.length < MIN_COLLAPSED_FILLER_LINE_LENGTH) return null
        val tail = line.substring(28, line.length - 1)
        if (tail.length < 7) return null
        if (!tail.all { it in FILLER_LOOKALIKES || it == '0' }) return null
        return line.substring(0, 28) + "<<<<<<<<<<<<<<<" + line.last()
    }

    private fun normalizeLine(line: String): String = buildString(line.length) {
        for (raw in line) {
            val c = when (raw) {
                '«', '»', '‹', '›' -> '<'
                else -> raw.uppercaseChar()
            }
            if (c in 'A'..'Z' || c in '0'..'9' || c == '<') {
                append(c)
            }
        }
    }

    private fun resolveBirthDate(yymmdd: String, referenceDate: LocalDate): LocalDate? {
        val yy = yymmdd.substring(0, 2).toInt()
        val mm = yymmdd.substring(2, 4).toInt()
        val dd = yymmdd.substring(4, 6).toInt()
        val century = (referenceDate.year / 100) * 100
        val currentCentury = safeDate(century + yy, mm, dd)
        if (currentCentury != null && !currentCentury.isAfter(referenceDate)) {
            return currentCentury
        }
        val previousCentury = safeDate(century - 100 + yy, mm, dd)
        return previousCentury?.takeIf { !it.isAfter(referenceDate) }
    }

    private fun resolveExpiryDate(yymmdd: String, referenceDate: LocalDate): LocalDate? {
        val yy = yymmdd.substring(0, 2).toInt()
        val mm = yymmdd.substring(2, 4).toInt()
        val dd = yymmdd.substring(4, 6).toInt()
        val minYear = referenceDate.year - 50
        val maxYear = referenceDate.year + 49
        val baseCentury = (referenceDate.year / 100) * 100
        val year = listOf(baseCentury - 100 + yy, baseCentury + yy, baseCentury + 100 + yy)
            .firstOrNull { it in minYear..maxYear }
            ?: return null
        return safeDate(year, mm, dd)
    }

    private fun safeDate(year: Int, month: Int, day: Int): LocalDate? = try {
        LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }
}
