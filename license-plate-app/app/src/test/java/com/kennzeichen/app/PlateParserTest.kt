package com.kennzeichen.app

import com.kennzeichen.app.ui.OcrBox
import com.kennzeichen.app.ui.OcrElement
import com.kennzeichen.app.ui.OcrSymbol
import com.kennzeichen.app.ui.ScanStabilizer
import com.kennzeichen.app.ui.parsePlate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PlateParserTest {

    private val codes = File("src/main/assets/kennzeichen.csv").readLines().drop(1)
        .map { it.substringBefore(';') }.filter { it.isNotBlank() }.toSet()

    /**
     * Words drawn with letters 100 high and 50 wide, 10 apart. A space is the normal gap between letters
     * and number (35), '_' the one at the seals (70). Each part is one word, unless [merged].
     */
    private fun plate(
        text: String, x: Float = 0f, y: Float = 0f, height: Float = 100f,
        symbols: Boolean = true, merged: Boolean = false
    ): List<OcrElement> {
        val scale = height / 100
        var left = x
        val words = mutableListOf<MutableList<OcrSymbol>>(mutableListOf())
        text.forEach { c ->
            if (c == ' ' || c == '_') {
                left += (if (c == '_') 60 else 25) * scale
                if (!merged) words.add(mutableListOf())
            } else {
                words.last().add(OcrSymbol(c.toString(), OcrBox(left, y, left + 50 * scale, y + height)))
                left += 60 * scale
            }
        }
        return words.filter { it.isNotEmpty() }.map { word ->
            OcrElement(
                word.joinToString("") { it.text },
                OcrBox(word.first().box.left, y, word.last().box.right, y + height),
                if (symbols) word else emptyList()
            )
        }
    }

    private fun read(text: String, symbols: Boolean = true, merged: Boolean = false) =
        parsePlate(plate(text, symbols = symbols, merged = merged), codes)

    @Test
    fun plainPlates() {
        assertEquals("B", read("B_AB 1234"))
        assertEquals("HH", read("HH_AB 123"))
        assertEquals("WÜ", read("WÜ_X 7"))
        assertEquals("BÜS", read("BÜS_A 12"))
        assertEquals("M", read("M_AB 123E"))
        assertEquals("KÖN", read("KÖN_AB 1H"))
    }

    @Test
    fun smallStripLetterIsIgnored() {
        val strip = plate("D", height = 40f, y = 55f)
        assertEquals("B", parsePlate(strip + plate("B_AB 1234", x = 80f), codes))
        // read into the same word
        val word = plate("B_AB 1234", x = 70f, merged = true).single()
        val d = OcrSymbol("D", OcrBox(0f, 55f, 25f, 95f))
        val merged = OcrElement("D" + word.text, OcrBox(0f, 0f, word.box.right, 100f), listOf(d) + word.symbols)
        assertEquals("B", parsePlate(listOf(merged), codes))
    }

    @Test
    fun codesStartingWithD() {
        assertEquals("DA", read("DA_AB 12"))
        assertEquals("D", read("D_AB 12"))
    }

    @Test
    fun fullSizeStripLetterWithSpaceIsNotGuessed() {
        // D and A apart: "DA", or the strip followed by "A"
        assertNull(read("D A_AB 12"))
        // there is no code "DB", so this D can only be the strip
        assertEquals("B", read("D B_AB 12"))
    }

    @Test
    fun sealsReadAsJunk() {
        listOf("O", "0", "8", ".", ":", "-", "•", "o", "8 0").forEach { junk ->
            assertEquals(junk, "B", read("B $junk AB 1234"))
            assertEquals(junk, "HH", read("HH $junk A 12", merged = true))
        }
    }

    /** The boxes ML Kit reports for a plate on which it takes the two seals for an "S". */
    private fun measured(letters: String, vararg spans: Pair<Int, Int>): List<OcrElement> {
        fun word(text: String, edges: List<Pair<Int, Int>>) = OcrElement(
            text,
            OcrBox(edges.first().first.toFloat(), 594f, edges.last().second.toFloat(), 685f),
            text.mapIndexed { i, c ->
                OcrSymbol(c.toString(), OcrBox(edges[i].first.toFloat(), 594f, edges[i].second.toFloat(), 685f))
            }
        )
        return listOf(word(letters, spans.toList()), word("1234", listOf(553 to 581, 578 to 615, 635 to 677, 686 to 715)))
    }

    @Test
    fun sealsReadAsLetter() {
        val spans = arrayOf(314 to 366, 382 to 420, 424 to 466, 486 to 528)
        assertEquals("B", parsePlate(measured("BSAB", *spans), codes))
        // the same letters with the seal gap after the S: that is Braunschweig
        assertEquals("BS", parsePlate(measured("BSAB", 270 to 314, 326 to 366, 424 to 466, 486 to 528), codes))
        // boxes that leave hardly any room before the number, which is a word of its own
        fun box(left: Int, right: Int) = OcrBox(left.toFloat(), 571f, right.toFloat(), 703f)
        val letters = listOf("T" to box(354, 427), "Ü" to box(455, 501), "S" to box(496, 547), "A" to box(577, 639))
        val tight = listOf(
            OcrElement("TÜSA", box(354, 639), letters.map { OcrSymbol(it.first, it.second) }),
            OcrElement("1", box(654, 693), listOf(OcrSymbol("1", box(654, 693))))
        )
        assertEquals("TÜ", parsePlate(tight, codes))
        // not a letter the seals could pass for
        assertNull(parsePlate(measured("BTAB", *spans), codes))
    }

    @Test
    fun codeLetterReadAsDigitGivesNothing() {
        // KO, WOB, BOR, DO, HB, BS, MG and GÖ with one letter taken for a digit
        listOf("K0_AB 12", "W0B_A 1", "B0R_A 1", "D0_AB 12", "H8_AB 12", "B5_AB 12", "M6_AB 12", "G0_AB 1")
            .forEach {
                assertNull(it, read(it))
                assertNull(it, read(it, merged = true))
            }
    }

    @Test
    fun wordThatIsACodeIsNotCutShort() {
        assertNull(read("ABI 2026"))
        assertNull(read("ABI 2026", merged = true))
    }

    @Test
    fun gapDecidesMergedWords() {
        assertEquals("B", read("B_AB 1234", merged = true))
        assertEquals("BA", read("BA_B 1234", merged = true))
        assertEquals("M", read("M_AB 1", merged = true))
    }

    @Test
    fun withoutGapsOnlyUnambiguousTextCounts() {
        assertNull(read("BAB 1234", symbols = false))
        assertNull(read("MAB 1234", symbols = false))
        assertEquals("HH", read("HHAB 1234", symbols = false))
        assertEquals("B", read("B AB 1234", symbols = false))
    }

    @Test
    fun wideGapWithoutValidCodeGivesNothing() {
        // the gap says "QA", which does not exist; "Q" alone neither
        assertNull(read("QA_B 12"))
        // no room for seals between the letters
        assertNull(read("AUTO 24"))
        assertNull(read("BAB 1234"))
    }

    @Test
    fun umlautsWithoutDots() {
        assertEquals("WÜ", read("WU_AB 12"))
        assertEquals("TÜ", read("TU_A 1"))
        // both exist: what was read counts
        assertEquals("MU", read("MU_AB 12"))
        assertEquals("MÜ", read("MÜ_AB 12"))
        assertEquals("BO", read("BO_AB 12"))
        assertEquals("BÖ", read("BÖ_AB 12"))
        // dots that do not belong there are not removed
        assertNull(read("HÜ_AB 12"))
    }

    @Test
    fun specialPlates() {
        assertEquals("Y", read("Y_123456"))
        assertEquals("THW", read("THW_81234"))
        assertEquals("BP", read("BP_12-345", merged = true))
        assertEquals("BD", read("BD_16-123"))
        assertEquals("NRW", read("NRW_4-1234"))
        assertEquals("B", read("B_P 123"))
        assertNull(read("BW 123", symbols = false))
        // digits directly after the code of a district, or a model badge
        assertNull(read("HH_1234"))
        assertNull(read("X 5"))
    }

    @Test
    fun otherTextGivesNothing() {
        listOf(
            "AUTOHAUS MÜLLER", "A 40", "B 27", "AUSFAHRT 12", "TEL 0711 123456", "BABY AN BORD",
            "HH", "1234", "B_AB", "B_AB 012", "B_AB 12345", "QQ_AB 12"
        ).forEach { assertNull(it, read(it)) }
    }

    @Test
    fun dealerFrameBelowThePlateIsIgnored() {
        val elements = plate("B_AB 1234") + plate("AUTOHAUS_HH 12", y = 130f, height = 25f)
        assertEquals("B", parsePlate(elements, codes))
    }

    @Test
    fun twoLinePlateIsNotReadFromItsLowerLine() {
        assertNull(parsePlate(plate("HH") + plate("X 123", y = 130f), codes))
    }

    @Test
    fun twoDifferentPlatesGiveNothing() {
        assertNull(parsePlate(plate("B_AB 1") + plate("M_AB 1", y = 300f), codes))
    }

    @Test
    fun onlyTextInsideTheFrameCounts() {
        val elements = plate("HH_AB 123", x = 100f, y = 100f)
        assertEquals("HH", parsePlate(elements, codes, OcrBox(80f, 80f, 700f, 220f)))
        assertNull(parsePlate(elements, codes, OcrBox(80f, 300f, 700f, 440f)))
        // a cut off code must not turn into another one
        assertNull(parsePlate(plate("HH_AB 123", x = 100f, y = 100f, merged = true), codes, OcrBox(140f, 80f, 700f, 220f)))
    }

    @Test
    fun codeHasToBeReadSeveralTimesInARow() {
        val stabilizer = ScanStabilizer(3)
        assertNull(stabilizer.offer("B"))
        assertNull(stabilizer.offer("B"))
        assertNull(stabilizer.offer(null))
        assertNull(stabilizer.offer("B"))
        assertNull(stabilizer.offer("BA"))
        assertNull(stabilizer.offer("BA"))
        assertEquals("BA", stabilizer.offer("BA"))
    }
}
