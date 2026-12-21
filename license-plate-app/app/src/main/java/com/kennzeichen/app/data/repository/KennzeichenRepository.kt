package com.kennzeichen.app.data.repository

import com.kennzeichen.app.data.database.AppDatabase
import com.kennzeichen.app.data.database.KennzeichenEntity
import kotlinx.coroutines.flow.Flow

class KennzeichenRepository(private val database: AppDatabase) {

    private val dao = database.kennzeichenDao()

    fun getAll(): Flow<List<KennzeichenEntity>> = dao.getAll()

    fun getByKuerzel(kuerzel: String): Flow<KennzeichenEntity?> = dao.getByKuerzel(kuerzel)

    fun search(query: String): Flow<List<KennzeichenEntity>> = dao.search("%$query%")

    fun getGefunden(): Flow<List<KennzeichenEntity>> = dao.getGefunden()

    fun getNichtGefunden(): Flow<List<KennzeichenEntity>> = dao.getNichtGefunden()

    fun getByBundesland(bundesland: String): Flow<List<KennzeichenEntity>> = dao.getByBundesland(bundesland)

    fun getCount(): Flow<Int> = dao.getCount()

    fun getGefundenCount(): Flow<Int> = dao.getGefundenCount()

    fun getAllBundeslaender(): Flow<List<String>> = dao.getAllBundeslaender()

    suspend fun markAsFound(kuerzel: String, zeit: Long, ort: String?, notiz: String?) {
        dao.markAsFound(kuerzel, zeit, ort, notiz)
    }

    suspend fun markAsNotFound(kuerzel: String) {
        dao.markAsNotFound(kuerzel)
    }

    fun calculatePunkte(kennzeichen: KennzeichenEntity): Int {
        // Sonderfall BÜS (Büsingen am Hochrhein) = 100 Punkte
        if (kennzeichen.kuerzel.equals("BÜS", ignoreCase = true) || kennzeichen.kuerzel.equals("BUS", ignoreCase = true)) {
            return 100
        }

        // Basispunkte basierend auf der Kennzeichen-Größe (seltener = mehr Punkte).
        // Fällt auf die Einwohnerzahl zurück, solange keine Kfz-Zahlen gepflegt sind.
        val groesse = firstPositive(kennzeichen.kfz, kennzeichen.gesamt, kennzeichen.bevoelkerung)

        return when {
            groesse <= 10_000 -> 10
            groesse <= 50_000 -> 8
            groesse <= 100_000 -> 6
            groesse <= 200_000 -> 4
            groesse <= 500_000 -> 2
            else -> 1
        }
    }

    fun getKennzeichenInfo(kennzeichen: KennzeichenEntity): String {
        val parts = mutableListOf<String>()
        parts += "${kennzeichen.kuerzel} steht für ${kennzeichen.stadt} (${kennzeichen.bundesland}, ${kennzeichen.typ})"
        val bewohner = kennzeichen.bevoelkerung
        if (bewohner != null && bewohner > 0) {
            parts += "${formatNumber(bewohner)} Einwohner"
        }
        val flaeche = kennzeichen.flaeche
        if (flaeche != null && flaeche > 0) {
            parts += "${flaeche.toInt()} km²"
        }
        return parts.joinToString(" · ") + "."
    }

    private fun firstPositive(vararg values: Int?): Int =
        values.firstOrNull { it != null && it > 0 } ?: 0

    private fun formatNumber(number: Int): String {
        return if (number >= 1_000_000) {
            "${number / 1_000_000}M"
        } else if (number >= 1_000) {
            "${number / 1_000}K"
        } else {
            number.toString()
        }
    }
}
