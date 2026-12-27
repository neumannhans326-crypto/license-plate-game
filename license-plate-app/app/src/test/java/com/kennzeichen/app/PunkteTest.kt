package com.kennzeichen.app

import com.kennzeichen.app.data.repository.DataLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PunkteTest {

    private val assets = File("src/main/assets")
    private val punkte = File(assets, "kennzeichen.csv").useLines { DataLoader.parsePunkte(it) }

    @Test
    fun everyCodeHasPoints() {
        val codes = File(assets, "kennzeichen.csv").readLines()
            .drop(1).filter { it.isNotBlank() }.map { it.substringBefore(';') }
        assertEquals(736, codes.size)
        assertEquals(codes.toSet(), punkte.keys)
    }

    @Test
    fun buesIsTheOnlyMaximum() {
        assertEquals(100, punkte["BÜS"])
        assertTrue(punkte.filterKeys { it != "BÜS" }.values.all { it in 1..50 })
    }

    @Test
    fun commonRareAndSpecialCodes() {
        val expected = mapOf(
            "B" to 1, "HH" to 1, "M" to 1, "DD" to 2, "MO" to 4, "AIB" to 6, "ZEL" to 7,
            "BEL" to 15, "LUK" to 15, "JB" to 15, "BRL" to 15,
            "SNH" to 25, "LE" to 25, "GRI" to 25,
            "X" to 50, "BD" to 30, "BYL" to 30, "BW" to 25, "Y" to 20, "THW" to 20, "BP" to 20, "NRW" to 15
        )
        assertEquals(expected, expected.mapValues { punkte[it.key] })
    }
}
