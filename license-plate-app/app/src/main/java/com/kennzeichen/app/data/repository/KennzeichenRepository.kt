package com.kennzeichen.app.data.repository

import com.kennzeichen.app.data.database.AppDatabase
import com.kennzeichen.app.data.database.KennzeichenEntity
import kotlinx.coroutines.flow.Flow

class KennzeichenRepository(
    private val database: AppDatabase,
    private val punkte: Map<String, Int>
) {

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

    /**
     * Points from assets/punkte.csv (see tools/punkte_build): 1-10 by number of
     * registered vehicles, 15 or 25 for very rare codes, fixed values for codes with
     * a special meaning, 100 for BÜS as the maximum.
     */
    fun calculatePunkte(kennzeichen: KennzeichenEntity): Int =
        punkte[kennzeichen.kuerzel] ?: DEFAULT_PUNKTE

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

    private fun formatNumber(number: Int): String {
        return if (number >= 1_000_000) {
            "${number / 1_000_000}M"
        } else if (number >= 1_000) {
            "${number / 1_000}K"
        } else {
            number.toString()
        }
    }

    private companion object {
        const val DEFAULT_PUNKTE = 5
    }
}
