package com.kennzeichen.app.data.repository

import android.content.Context
import com.kennzeichen.app.data.database.KennzeichenEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What the album tells about a plate code: the districts in which it is issued with their inhabitants and
 * area in km², and how many vehicles carry it, if that is known. [estimated] marks a rounded estimate.
 */
data class CodeFacts(val area: String, val inhabitants: Int, val squareKilometres: Int, val vehicles: Int?, val estimated: Boolean)

/**
 * Loads the license plate catalog from the bundled CSV file (assets/kennzeichen.csv).
 * The CSV is semicolon separated with a header row.
 */
class DataLoader(private val context: Context) {

    suspend fun loadKennzeichenData(): List<KennzeichenEntity> = withContext(Dispatchers.IO) {
        val content = context.assets.open("kennzeichen.csv").bufferedReader().use { it.readText() }
        val lines = content.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return@withContext emptyList()

        val headers = lines.first().split(';').map { it.trim() }
        val headerIndex = headers.withIndex().associate { (index, name) -> name to index }

        lines.drop(1).mapNotNull { line ->
            val row = line.split(';')
            val kuerzel = cell(row, headerIndex, "Kürzel")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null

            KennzeichenEntity(
                kuerzel = kuerzel,
                stadt = cell(row, headerIndex, "Stadt").orEmpty(),
                bundesland = cell(row, headerIndex, "Bundesland").orEmpty(),
                typ = cell(row, headerIndex, "Typ").orEmpty(),
                bevoelkerung = cell(row, headerIndex, "Bevölkerung")?.toIntOrNull(),
                flaeche = cell(row, headerIndex, "Fläche")?.toDoubleOrNull(),
                kennzeichenStart = cell(row, headerIndex, "Kennzeichen_Start"),
                kennzeichenEnde = cell(row, headerIndex, "Kennzeichen_Ende"),
                istStadt = cell(row, headerIndex, "Ist_Stadt").toBooleanStrict(),
                istLandkreis = cell(row, headerIndex, "Ist_Landkreis").toBooleanStrict(),
                istRegion = cell(row, headerIndex, "Ist_Region").toBooleanStrict(),
                istKreis = cell(row, headerIndex, "Ist_Kreis").toBooleanStrict(),
                istRegionKreis = cell(row, headerIndex, "Ist_Region_Kreis").toBooleanStrict(),
                gesamt = cell(row, headerIndex, "Gesamt")?.toIntOrNull(),
                kfz = cell(row, headerIndex, "Kfz")?.toIntOrNull(),
                kraftrad = cell(row, headerIndex, "Kraftrad")?.toIntOrNull(),
                lastkraftwagen = cell(row, headerIndex, "Lastkraftwagen")?.toIntOrNull(),
                zugmaschine = cell(row, headerIndex, "Zugmaschine")?.toIntOrNull(),
                anhanger = cell(row, headerIndex, "Anhänger")?.toIntOrNull(),
                sonstige = cell(row, headerIndex, "Sonstige")?.toIntOrNull(),
                istGefunden = false
            )
        }
    }

    /** Points per plate code from the column "Punkte" of assets/kennzeichen.csv. */
    fun loadPunkte(): Map<String, Int> =
        context.assets.open("kennzeichen.csv").bufferedReader().useLines { parsePunkte(it) }

    /** Facts per plate code from assets/statistik.csv; the special codes have none. */
    fun loadStatistik(): Map<String, CodeFacts> =
        context.assets.open("statistik.csv").bufferedReader().useLines { parseStatistik(it) }

    private fun cell(row: List<String>, headerIndex: Map<String, Int>, header: String): String? {
        val index = headerIndex[header] ?: return null
        return row.getOrNull(index)?.trim()
    }

    private fun String?.toBooleanStrict(): Boolean = this?.trim().equals("true", ignoreCase = true)

    companion object {
        fun parsePunkte(lines: Sequence<String>): Map<String, Int> {
            val rows = lines.filter { it.isNotBlank() }.map { line -> line.split(';').map { it.trim() } }.iterator()
            val header = rows.next()
            val kuerzel = header.indexOf("Kürzel")
            val punkte = header.indexOf("Punkte")
            return rows.asSequence().associate { it[kuerzel] to it[punkte].toInt() }
        }

        fun parseStatistik(lines: Sequence<String>): Map<String, CodeFacts> =
            lines.drop(1).filter { it.isNotBlank() }.associate { line ->
                val row = line.split(';')
                row[0] to CodeFacts(row[1], row[2].toInt(), row[3].toInt(), row[4].toIntOrNull(), row[5] == "1")
            }
    }
}
