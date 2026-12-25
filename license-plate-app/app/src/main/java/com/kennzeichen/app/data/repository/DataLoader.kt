package com.kennzeichen.app.data.repository

import android.content.Context
import com.kennzeichen.app.data.database.KennzeichenEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    /** Points per plate code from assets/punkte.csv (small file, header row first). */
    fun loadPunkte(): Map<String, Int> =
        context.assets.open("punkte.csv").bufferedReader().useLines { parsePunkte(it) }

    private fun cell(row: List<String>, headerIndex: Map<String, Int>, header: String): String? {
        val index = headerIndex[header] ?: return null
        return row.getOrNull(index)?.trim()
    }

    private fun String?.toBooleanStrict(): Boolean = this?.trim().equals("true", ignoreCase = true)

    companion object {
        fun parsePunkte(lines: Sequence<String>): Map<String, Int> =
            lines.drop(1).filter { it.isNotBlank() }.associate { line ->
                val (kuerzel, punkte) = line.split(';')
                kuerzel.trim() to punkte.trim().toInt()
            }
    }
}
