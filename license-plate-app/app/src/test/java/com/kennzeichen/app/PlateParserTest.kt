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

    /**
     * Boxes exactly as ML Kit reported them in the emulator: one string per word, "text,left,top,right,bottom"
     * followed by the same for every character. They are far from precise: the box of a letter next to the
     * seals is often much wider than the letter.
     */
    private fun recorded(vararg words: String): List<OcrElement> = words.map { word ->
        val parts = word.split(';').map { part ->
            val (text, left, top, right, bottom) = part.split(',')
            OcrSymbol(text, OcrBox(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()))
        }
        OcrElement(parts[0].text, parts[0].box, parts.drop(1))
    }

    /** Like [recorded], from a photo of a car and with the guide frame of the camera; letters and digits changed. */
    private fun photo(frame: OcrBox, vararg words: String) = parsePlate(recorded(*words), codes, frame)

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
    fun oneLetterCodeWhoseFirstBoxReachesIntoTheSealSpace() {
        // "B (seals) E 77" in the camera: the box of the B is 1.2 times as wide as the letters are high
        val camera = recorded(
            "BE77,281,568,729,713;B,281,569,458,713;E,500,568,579,712;7,608,568,657,712;7,664,568,729,712",
            "D,261,667,277,701;D,261,667,277,701"
        )
        assertEquals("B", parsePlate(camera, codes, OcrBox(220.8f, 575.2f, 739.2f, 704.8f)))
        assertEquals("S", parsePlate(recorded(
            "SE,320,556,578,712;S,320,556,446,712;E,492,556,578,712",
            "77,615,556,707,712;7,615,556,660,712;7,670,556,707,712"
        ), codes))
        assertEquals("W", parsePlate(recorded(
            "WE,357,564,596,704;W,357,564,474,704;E,517,564,596,704",
            "77,629,564,715,704;7,629,564,671,704;7,680,564,715,704"
        ), codes))
        assertEquals("K", parsePlate(recorded(
            "KA,260,561,536,706;K,260,564,455,706;A,494,562,536,702",
            "77,563,559,716,701;7,563,560,669,701;7,676,559,716,699"
        ), codes))
    }

    @Test
    fun twoLetterCodeIsNotSplitWhenItsRecognitionLetterIsLost() {
        // "BE (seals) 77" and "MM (seals) 77": the widest space within a code, and a wide first box
        assertNull(parsePlate(recorded(
            "BE77,296,568,752,712;B,296,568,368,712;E,400,568,464,712;7,592,568,656,712;7,688,568,752,712"
        ), codes))
        assertNull(parsePlate(recorded(
            "MM77,348,592,656,686;M,348,592,448,686;M,463,592,531,686;7,573,592,628,686;7,637,592,656,686"
        ), codes))
        assertNull(parsePlate(recorded(
            "MM77,236,556,744,712;M,236,556,434,712;M,445,556,539,712;7,603,556,686,712;7,699,556,744,712"
        ), codes))
        assertNull(parsePlate(recorded(
            "MM123,220,573,795,702;M,220,579,372,702;M,400,577,510,699;1,577,575,670,697;2,690,574,748,695;3,767,573,795,694"
        ), codes))
    }

    @Test
    fun smallSealGapAloneOrWideBoxAloneIsNotEnough() {
        fun be(width: Int, gap: Int) = listOf(
            OcrElement(
                "BE", OcrBox(0f, 0f, width + gap + 50f, 100f),
                listOf(
                    OcrSymbol("B", OcrBox(0f, 0f, width.toFloat(), 100f)),
                    OcrSymbol("E", OcrBox(width + gap.toFloat(), 0f, width + gap + 50f, 100f))
                )
            )
        ) + plate("77", x = width + gap + 85f)
        assertNull(parsePlate(be(width = 50, gap = 29), codes))
        assertNull(parsePlate(be(width = 120, gap = 23), codes))
        assertEquals("B", parsePlate(be(width = 120, gap = 29), codes))
    }

    @Test
    fun twoLetterCodeNeverGivesItsFirstLetter() {
        assertEquals("BE", parsePlate(recorded(
            "BEA,282,590,546,686;B,282,590,412,686;E,408,590,469,686;A,512,590,546,686",
            "77,576,590,660,686;7,576,590,612,686;7,626,590,660,686"
        ), codes))
        assertEquals("BE", parsePlate(recorded(
            "BESA,204,556,584,712;B,204,556,361,712;E,370,556,438,712;S,472,556,540,712;A,558,556,584,712",
            "77,632,556,768,712;7,632,556,688,712;7,712,556,768,712"
        ), codes))
        // the second letter of BS, ES and AB can pass for the seals: nothing rather than B, E or A
        assertNull(parsePlate(recorded(
            "BSE,397,592,547,676;B,397,592,432,676;S,435,592,477,676;E,501,592,547,676",
            "77,567,592,616,676;7,567,592,591,676;7,596,592,616,676"
        ), codes))
        assertNull(parsePlate(recorded(
            "ESC,194,556,567,711;E,194,556,395,709;S,422,558,475,709;C,502,559,567,710",
            "77,622,560,755,712;7,622,560,675,711;7,702,561,755,712"
        ), codes))
        assertNull(parsePlate(recorded(
            "ABEC,299,585,565,693;A,299,585,360,693;B,378,585,427,693;E,446,585,490,693;C,514,585,565,693",
            "77,607,585,711,693;7,607,585,650,693;7,668,585,711,693"
        ), codes))
    }

    @Test
    fun oOrSealLetterThatMakesALongerCodeIsNotCutOff() {
        // HO: the O can be taken for the seals, H alone must not count
        assertEquals("HO", photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "HOKR,367,585,510,666;H,367,586,392,653;O,381,587,422,656;K,443,593,485,662;R,484,598,509,665",
            "47,523,601,586,673;4,523,602,556,670;7,559,605,586,673"
        ))
        assertNull(photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "HOKR,321,581,530,687;H,321,582,387,661;O,373,591,431,669;K,446,605,507,683;R,506,616,530,687",
            "47,534,620,623,704;4,534,621,583,697;7,576,628,623,704"
        ))
    }

    @Test
    fun codeEndingInASealLetterIsNotCutOff() {
        // LB and BS, not L and B
        assertNull(photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "LB,363,598,419,658;L,363,598,392,657;B,391,599,419,657",
            "XK,425,600,506,661;X,425,600,494,660;K,499,603,506,661",
            "447E,516,603,634,666;4,516,603,541,661;4,544,604,569,662;7,570,605,598,663;E,604,607,634,666"
        ))
        assertEquals("BS", photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "BS,384,621,470,672;B,384,623,449,672;S,448,621,470,667",
            "EK,473,617,516,665;E,473,619,495,665;K,495,617,516,663",
            "4726,523,609,605,661;4,523,615,543,661;7,544,613,563,659;2,564,611,584,657;6,582,610,605,656"
        ))
    }

    @Test
    fun stripReadAsALetterInFrontOfTheCodeGivesNothing() {
        // the blue strip read as a letter: not SL (it is LB), not EW (it is WOB)
        assertNull(photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "SLB,343,599,426,669;S,343,600,380,666;L,382,602,410,667;B,414,604,426,668",
            "XK,436,605,511,673;X,436,605,494,672;K,498,609,511,673",
            "447E,520,610,637,682;4,520,611,547,676;4,547,613,574,678;7,574,614,603,679;E,608,616,637,681"
        ))
        assertNull(photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "EWOB,244,598,479,702;E,244,609,317,702;W,326,605,367,696;O,370,602,408,693;B,415,597,479,690",
            "KR,483,591,572,685;K,483,594,528,685;R,525,591,572,682",
            "347,583,581,709,679;3,583,587,626,678;4,626,584,665,675;7,664,582,709,673"
        ))
    }

    @Test
    fun letterOBehindADigitIsAZero() {
        // a historic plate with "500O" style number
        assertEquals("H", photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "H-KT470OH,306,589,676,695;H,306,590,397,674;-,393,596,424,675;K,429,599,465,679;T,466,601,501,681;4,505,604,540,684;7,546,607,576,686;0,570,609,601,688;O,607,612,643,692;H,648,615,676,694"
        ))
    }

    @Test
    fun sealsReadAsE() {
        // the seals taken for an E, which may also be the last letter of a code (EBE, not EB)
        assertEquals("TÜ", photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "TüeXK,417,605,534,656;T,417,606,443,652;ü,452,607,468,653;e,466,607,484,653;X,494,608,515,654;K,519,609,534,655",
            "47,547,610,588,657;4,547,610,567,656;7,572,611,588,657"
        ))
        assertEquals("WÜ", photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "WüeK,228,594,520,694;W,228,594,370,694;ü,386,594,427,694;e,435,594,479,694;K,500,594,520,694",
            "319,534,594,702,694;3,534,594,586,694;1,588,594,634,694;9,638,594,702,694"
        ))
        assertEquals("EBE", photo(
            OcrBox(276f, 389f, 1004.0f, 571f),
            "EBESKR,388,395,732,531;E,388,405,442,531;B,451,402,499,528;E,511,401,560,527;S,568,399,625,525;K,654,396,701,522;R,704,396,732,521",
            "47,781,391,855,518;4,781,392,819,518;7,824,392,855,517"
        ))
    }

    @Test
    fun slantedPlateReachingOverTheFrame() {
        // the box of a slanted word is taller than the frame
        assertEquals("BB", photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "BB,259,566,414,684;B,259,567,344,675;B,343,577,414,683",
            "QR,409,586,501,695;Q,409,586,457,689;R,449,591,501,695",
            "347E,508,598,688,718;3,508,598,556,701;4,552,604,600,707;7,591,609,639,712;E,636,614,688,718"
        ))
    }

    @Test
    fun foreignPlateStartingWithBpGivesNothing() {
        // an Austrian police plate: a German "BP" has its digits as two and three
        assertNull(photo(
            OcrBox(220.8f, 575.2f, 739.2f, 704.8f),
            "BP30017,351,614,613,693;B,351,615,424,681;P,413,619,450,683;3,475,622,513,686;0,510,625,536,688;0,542,627,566,690;1,563,628,587,691;7,592,630,612,693"
        ))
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
