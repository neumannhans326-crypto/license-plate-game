package com.kennzeichen.app.data.repository

import androidx.room.withTransaction
import com.kennzeichen.app.data.database.AppDatabase
import com.kennzeichen.app.data.database.ScannedKennzeichenEntity
import kotlinx.coroutines.flow.Flow

class ScannedRepository(private val database: AppDatabase) {

    private val dao = database.scannedKennzeichenDao()

    fun getAll(): Flow<List<ScannedKennzeichenEntity>> = dao.getAll()

    fun getByKennzeichen(kennzeichen: String): Flow<ScannedKennzeichenEntity?> = dao.getByKennzeichen(kennzeichen)

    fun getByPlayer(playerId: Long): Flow<List<ScannedKennzeichenEntity>> = dao.getByPlayer(playerId)

    suspend fun isScanned(kennzeichen: String): Boolean {
        return dao.getByKennzeichenSync(kennzeichen) != null
    }

    suspend fun addScanned(kennzeichen: String, playerId: Long, punkte: Int): Long {
        val entity = ScannedKennzeichenEntity(
            kennzeichen = kennzeichen,
            playerId = playerId,
            punkte = punkte,
            timestamp = System.currentTimeMillis()
        )
        return dao.insert(entity)
    }

    /**
     * Takes back one find: its row, the found flag of the catalog entry and the points it gave, all or
     * nothing. Does nothing if the find is gone already or belongs to someone else, so it works only once.
     */
    suspend fun undo(scanId: Long, playerId: Long) {
        database.withTransaction {
            val scan = dao.getByIdSync(scanId)
            if (scan != null && scan.playerId == playerId) {
                dao.deleteById(scan.id)
                database.kennzeichenDao().markAsNotFound(scan.kennzeichen)
                database.playerDao().subtractPoints(scan.playerId, scan.punkte)
            }
        }
    }

    /** Empties the album and sets all points to zero, all or nothing. The players stay. */
    suspend fun resetProgress() {
        database.withTransaction {
            dao.deleteAll()
            database.kennzeichenDao().markAllAsNotFound()
            database.playerDao().resetPoints()
        }
    }

    fun getTotalPoints(): Flow<Int?> = dao.getTotalPoints()

    fun getScannedCount(): Flow<Int> = dao.getScannedCount()
}
