package com.kennzeichen.app.ui

/*
 * Reads the code of a German plate from recognised text. Pure Kotlin, so that it can be tested without
 * Android. Rather no code than a wrong one: a find gives points.
 */

data class OcrBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2
}

data class OcrSymbol(val text: String, val box: OcrBox)

/** A word; [symbols] is empty if the recogniser does not tell where the single characters are. */
data class OcrElement(val text: String, val box: OcrBox, val symbols: List<OcrSymbol> = emptyList())

/** Federal and state codes: digits follow the code directly, without further letters. */
private val SpecialCodes = setOf(
    "BD", "BP", "BW", "X", "Y", "THW",
    "BWL", "BYL", "BBL", "HEL", "LSA", "LSN", "MVL", "NL", "NRW", "RPL", "SAL", "SH", "THL"
)

// all gaps and sizes are relative to the height of the lettering
/** Letters that the seals are taken for. */
private const val SealLetters = "SBGCQE"

/** Letters that the blue EU strip with its D is taken for. */
private const val StripLetters = "BES"

private const val NUMBER_GAP = 0.2f
private const val MIN_SEAL_GAP = 0.3f
private const val CLEAR_GAP = 0.35f
private const val ROW_GAP = 2.5f
private const val STRIP_GAP = 0.22f
private const val LETTER_GAP = 0.15f
/** How far above or below the guide frame a line may reach, in frame heights: a slanted plate has a tall box. */
private const val FRAME_SLACK = 0.25f
/** No letter is this wide: such a box reaches into the space next to the letter. */
private const val SWOLLEN_WIDTH = 0.8f
/** The seal gap behind such a box, which comes out too small. Within a code up to 0.23 was seen then. */
private const val SWOLLEN_SEAL_GAP = 0.27f

private class Glyph(val char: Char, val box: OcrBox, val element: Int, val exact: Boolean) {
    val isLetter get() = char in 'A'..'Z' || char in "ÄÖÜ"
    val isDigit get() = char in '0'..'9'
    val isMark get() = !isLetter && !isDigit

    /** Whether the space between the two is known and not just guessed from the width of a word. */
    fun measurable(other: Glyph) = element != other.element || (exact && other.exact)
}

/**
 * The plate code in [elements], or null if there is none or it is not certain. Only [codes] count.
 * With a [frame], lines that are not completely inside it are ignored.
 */
fun parsePlate(elements: List<OcrElement>, codes: Set<String>, frame: OcrBox? = null): String? {
    val rows = rowsOf(elements).filter { row -> frame == null || row.all { it.box.isIn(frame) } }
    val found = rows.mapNotNull { row ->
        readRow(row, codes, lowerLine = rows.any { it !== row && isAbove(it, row) })
            ?.let { it to lettering(row) }
    }
    val tallest = found.maxOfOrNull { it.second } ?: return null
    // two different plates of about the same size: no way to tell which one is meant
    return found.filter { it.second * 1.3f > tallest }.map { it.first }.distinct().singleOrNull()
}

private fun OcrBox.isIn(frame: OcrBox): Boolean {
    val x = frame.width * 0.03f
    val y = frame.height * FRAME_SLACK
    return left >= frame.left - x && right <= frame.right + x && top >= frame.top - y && bottom <= frame.bottom + y
}

private fun glyphs(element: OcrElement, index: Int): List<Glyph> {
    fun chars(text: String) = text.uppercase().filterNot { it.isWhitespace() }
    if (element.symbols.isNotEmpty()) {
        return element.symbols.flatMap { symbol -> chars(symbol.text).map { Glyph(it, symbol.box, index, true) } }
    }
    val text = chars(element.text)
    val box = element.box
    val step = box.width / text.length.coerceAtLeast(1)
    return text.mapIndexed { i, char ->
        Glyph(char, OcrBox(box.left + i * step, box.top, box.left + (i + 1) * step, box.bottom), index, false)
    }
}

/** Words of about the same size side by side, whatever the recogniser took for a line. */
private fun rowsOf(elements: List<OcrElement>): List<List<Glyph>> {
    val rows = mutableListOf<MutableList<OcrElement>>()
    elements.filter { it.box.height > 0 && it.text.isNotBlank() }.sortedBy { it.box.left }.forEach { element ->
        val box = element.box
        val row = rows.firstOrNull { row ->
            val last = row.maxBy { it.box.right }.box
            val low = minOf(last.height, box.height)
            maxOf(last.height, box.height) < low * 1.6f &&
                kotlin.math.abs(last.centerY - box.centerY) < low * 0.5f &&
                box.left - last.right < low * ROW_GAP
        }
        if (row != null) row.add(element) else rows.add(mutableListOf(element))
    }
    var index = 0
    return rows.map { row -> row.flatMap { glyphs(it, index++) }.sortedBy { it.box.centerX } }
}

private fun lettering(row: List<Glyph>): Float {
    val heights = row.filterNot { it.isMark }.ifEmpty { row }.map { it.box.height }.sorted()
    return heights[heights.size / 2]
}

/** A second line of similar size on top: a two-line plate, whose lower line says nothing about the code. */
private fun isAbove(other: List<Glyph>, row: List<Glyph>): Boolean {
    val height = lettering(row)
    val distance = row.minOf { it.box.top } - other.maxOf { it.box.bottom }
    return lettering(other) > height * 0.6f && distance > -height * 0.3f && distance < height &&
        other.minOf { it.box.left } < row.maxOf { it.box.right } && other.maxOf { it.box.right } > row.minOf { it.box.left }
}

private fun readRow(row: List<Glyph>, codes: Set<String>, lowerLine: Boolean): String? {
    val height = lettering(row)
    // small letters between the large ones are stickers and seals
    var line = row.map { if (!it.isMark && it.box.height < height * 0.6f) Glyph('·', it.box, it.element, it.exact) else it }
        .dropWhile { it.isMark }.dropLastWhile { it.isMark }
    // the small D on the blue EU strip
    if (row.size > 1 && row[0].char == 'D' && row[0].box.height < height * 0.7f) {
        line = row.drop(1).dropWhile { it.isMark || it.box.height < height * 0.6f }.dropLastWhile { it.isMark }
    }
    if (line.isEmpty()) return null

    // a letter O behind a digit is a zero
    line = line.toMutableList().also {
        for (i in 1 until it.size) {
            val glyph = it[i]
            if (glyph.char == 'O' && it[i - 1].isDigit) it[i] = Glyph('0', glyph.box, glyph.element, glyph.exact)
        }
    }

    // the number at the end: digits, possibly followed by E (electric) or H (historic)
    var end = line.size
    if (end > 1 && line[end - 1].char in "EH" && line[end - 2].isDigit) end--
    var start = end
    while (start > 0 && (line[start - 1].isDigit || line[start - 1].isMark)) start--
    val number = line.subList(start, end).filter { it.isDigit }
    if (number.isEmpty() || number.size > 6 || number[0].char == '0') return null

    val head = line.subList(0, start)
    // federal police: two digits, a gap or dash, three digits ("BP 12-345"). Others write "BP" too.
    val digits = line.subList(start, end)
    val twoGroups = number.size == 5 && digits.indexOf(number[2]).let { i ->
        digits[i - 1].isMark || (number[2].box.left - number[1].box.right) / height >= NUMBER_GAP
    }
    val n = head.size
    if (n == 0) return null

    fun gap(i: Int, j: Int): Float? =
        if (head[i].measurable(head[j])) (head[j].box.left - head[i].box.right) / height else null

    // the widest space, if it stands out: the seals sit there
    val solid = head.indices.filter { !head[it].isMark && !head[it].isDigit }
    val gaps = solid.zipWithNext().mapNotNull { (i, j) -> gap(i, j)?.let { Triple(i, j, it) } }.sortedByDescending { it.third }
    val wide = gaps.firstOrNull()?.takeIf {
        it.third >= CLEAR_GAP && it.third >= 2 * maxOf(0.1f, gaps.getOrNull(1)?.third ?: 0f)
    }

    // "B (seals) E": the box of the B reaches into the seals, so that the gap behind it looks too small. Only
    // for two letters, one before and one behind the seals; the D could be the one of the EU strip.
    val swollen = n == 2 && head[0].isLetter && head[1].isLetter && head[0].char != 'D' && head[0].exact &&
        head[0].box.width / height >= SWOLLEN_WIDTH && (gap(0, 1) ?: 0f) >= SWOLLEN_SEAL_GAP
    val sealGap = if (swollen) SWOLLEN_SEAL_GAP else MIN_SEAL_GAP

    // doubtful: counts against other readings, but is not enough on its own
    class Reading(val code: String, val clear: Boolean, val doubtful: Boolean = false)

    val readings = mutableListOf<Reading>()
    // codes that a shorter reading would have cut off
    val longerCodes = mutableListOf<String>()
    for (a in 1..minOf(3, n)) {
        val read = head.subList(0, a)
        if (read.any { !it.isLetter }) break
        val code = catalogueCode(read.joinToString("") { it.char.toString() }, codes) ?: continue
        // federal and state plates: nothing but the number follows the code
        if (code in SpecialCodes && (code != "BP" || twoGroups) && !lowerLine && number.size >= 3 && wide == null &&
            head.subList(a, n).all { it.isMark || it.isDigit }
        ) {
            readings += Reading(code, false)
        }
        for (b in a until n) {
            if (number.size > 4) break
            val junk = head.subList(a, b)
            val rest = head.subList(b, n)
            if (rest.size > 2 || rest.any { it.char !in 'A'..'Z' }) continue
            // the letters behind the seals stand together
            if ((b until n - 1).any { (gap(it, it + 1) ?: 0f) >= CLEAR_GAP }) continue
            // what the seals are read as
            if (junk.size > 3) continue
            // Something close to the code with the seal gap after it is a letter of the code, maybe misread
            // as a digit (KO as K0): then the shorter code must not count. Seals have no such gap after them.
            val first = (a until b).firstOrNull { !head[it].isMark }
            if (first != null) {
                val next = (first + 1..b).first { !head[it].isMark }
                val before = gap(a - 1, first)
                val after = gap(first, next)
                if (before != null && after != null && before < MIN_SEAL_GAP && after >= MIN_SEAL_GAP) {
                    // an O right next to the code is simply read as its letter
                    if (head[first].isDigit || (head[first].char == 'O' && before >= LETTER_GAP)) return null
                    continue
                }
            }
            var doubtful = false
            val letters = junk.indices.filter { junk[it].isLetter && junk[it].char != 'O' }
            if (letters.isNotEmpty()) {
                // The two round seals can pass for a letter. It is one if no seal gap follows it, so that the
                // code cannot end there, and no seal gap precedes it unless there are two letters after it.
                val i = a + (letters.singleOrNull() ?: continue)
                if (head[i].char !in SealLetters) continue
                val before = gap(i - 1, i) ?: continue
                val after = gap(i, i + 1) ?: continue
                if (after >= MIN_SEAL_GAP || (before >= MIN_SEAL_GAP && rest.size < 2)) continue
                // "BS (seals) E": with room behind it, a letter that would make another code may well be part of it
                doubtful = a == 1 && after > LETTER_GAP &&
                    catalogueCode("${head[0].char}${head[i].char}", codes) != null
                // only with the number set apart, as on a plate: a word of its own or clearly spaced
                val letter = head[n - 1]
                val digit = line[start]
                if (digit.element == letter.element && (digit.box.left - letter.box.right) / height < NUMBER_GAP) continue
            }
            // the wide space has to lie between code and letters
            if (wide != null && (a - 1 > wide.first || b < wide.second)) continue
            val space = gap(a - 1, b)
            // on a plate the seals always keep code and letters apart
            if (space != null && space < sealGap) continue
            // "HO" seen as "H" and junk: an O or seal letter close to the code that makes another code is part of it
            if (b > a && (head[a].char == 'O' || head[a].char in SealLetters) && (gap(a - 1, a) ?: 1f) < LETTER_GAP) {
                val longer = catalogueCode((0..a).joinToString("") { head[it].char.toString() }, codes)
                if (longer != null) {
                    longerCodes += longer
                    continue
                }
            }
            val inner = ((0 until a - 1) + (b until n - 1)).maxOfOrNull { gap(it, it + 1) ?: 0f } ?: 0f
            readings += Reading(code, space != null && space >= CLEAR_GAP && space >= 2 * maxOf(0.1f, inner), doubtful)
        }
    }
    val clear = readings.filter { it.clear }
    val code = clear.ifEmpty { readings }.map { it.code }.distinct().singleOrNull()
    if (code != null && readings.filter { it.code == code }.all { it.doubtful }) return null

    if (code != null && longerCodes.any { !code.startsWith(it) }) return null

    // the strip read as a letter in front of the code: "S LB XN" is not "SL"
    if (code != null && code.length < 3 && n >= 5 && head[0].char in StripLetters && (2..3).any { length ->
            (0 until length).all { (gap(it, it + 1) ?: 1f) < LETTER_GAP } &&
                catalogueCode((1..length).joinToString("") { head[it].char.toString() }, codes) != null
        }
    ) return null

    // without a seal gap, letters that are a code as a whole ("ABI 2026") are not a shorter one
    if (code != null && wide == null && !swollen) {
        val whole = catalogueCode(head.filter { it.isLetter }.joinToString("") { it.char.toString() }, codes)
        if (whole != null && whole.length > code.length) return null
    }

    // a D with room behind it may be the one of the EU strip, even if it was read in full size
    if (n < 2 || head[0].char != 'D' || (gap(0, 1) ?: 0f) < STRIP_GAP) return code
    return when {
        readings.isEmpty() -> readRow(row.drop(1), codes, lowerLine)
        code != null && code.length > 1 && catalogueCode(code.drop(1), codes) != null -> null
        else -> code
    }
}

/** The code as it is in the catalogue; umlauts whose dots got lost are restored if only one code fits. */
private fun catalogueCode(read: String, codes: Set<String>): String? {
    if (read in codes) return read
    var variants = listOf("")
    read.forEach { char ->
        val dotted = when (char) {
            'A' -> 'Ä'
            'O' -> 'Ö'
            'U' -> 'Ü'
            else -> null
        }
        variants = variants.flatMap { start -> listOfNotNull(start + char, dotted?.let { start + it }) }
    }
    return variants.filter { it in codes }.singleOrNull()
}

/** Accepts a code only after it has been read in [required] frames in a row. */
class ScanStabilizer(private val required: Int = 3) {
    private var last: String? = null
    private var count = 0

    fun offer(code: String?): String? {
        count = if (code != null && code == last) count + 1 else 1
        last = code
        return code?.takeIf { count >= required }
    }
}
