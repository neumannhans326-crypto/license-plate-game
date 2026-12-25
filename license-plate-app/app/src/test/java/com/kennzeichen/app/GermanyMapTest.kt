package com.kennzeichen.app

import com.kennzeichen.app.data.repository.DataLoader
import com.kennzeichen.app.data.repository.GermanyMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.ui.geometry.Offset
import java.io.File

class GermanyMapTest {

    private val assets = File("src/main/assets")
    private val map = File(assets, "karte.txt").useLines { GermanyMap.parse(it.toList()) }
    private val statistik = File(assets, "statistik.csv").useLines { DataLoader.parseStatistik(it) }

    /** code -> Bundesland */
    private val catalog = File(assets, "kennzeichen.csv").readLines()
        .drop(1).filter { it.isNotBlank() }.map { it.split(';') }.associate { it[0] to it[2] }
    private val special = setOf(
        "BD", "BP", "BW", "BWL", "BYL", "BBL", "HEL", "LSA", "LSN", "MVL", "NL", "NRW", "RPL", "SAL", "SH", "THL", "THW", "X", "Y"
    )

    @Test
    fun everyCodeIsOnTheMapExceptTheSpecialOnes() {
        val onMap = map.regions.flatMap { it.codes }.toSet()
        assertEquals(catalog.keys - special, onMap)
        assertEquals(catalog.keys - special, statistik.keys)
    }

    @Test
    fun regionsLieInTheirBundesland() {
        val states = map.regions.map { it.bundesland }.toSet()
        assertEquals(16, states.size)
        // a special code colors a whole state, so the names have to match those of the catalog
        assertEquals(states, catalog.values.toSet() - "bundesweit")
    }

    @Test
    fun aTapInTheMiddleHitsTheRegion() {
        map.regions.forEach { assertEquals(it.name, it.index, map.regionAt(it.middle)?.index) }
        assertNull(map.regionAt(Offset(0f, 0f)))
    }

    @Test
    fun townInsideOfItsDistrict() {
        val names = map.regionsOf("RO").map { it.name }
        assertEquals(setOf("Stadt Rosenheim", "Landkreis Rosenheim"), names.toSet())
    }

    @Test
    fun factsAreUsable() {
        assertTrue(statistik.values.all { it.inhabitants > 0 && it.squareKilometres > 0 && (it.vehicles ?: 1) > 0 })
        assertEquals(780, statistik.getValue("AIC").squareKilometres)
        assertEquals(128090, statistik.getValue("MO").vehicles)
        // codes without a published number
        assertEquals(setOf("BÜS", "MU", "MUC", "WBG"), statistik.filterValues { it.vehicles == null }.keys)
    }
}
