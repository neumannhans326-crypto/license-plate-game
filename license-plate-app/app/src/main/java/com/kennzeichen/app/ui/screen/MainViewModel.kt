package com.kennzeichen.app.ui.screen

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kennzeichen.app.data.database.AppDatabase
import com.kennzeichen.app.data.database.KennzeichenEntity
import com.kennzeichen.app.data.repository.CodeFacts
import com.kennzeichen.app.data.repository.KennzeichenRepository
import com.kennzeichen.app.data.repository.PlayerRepository
import com.kennzeichen.app.data.repository.ScannedRepository
import com.kennzeichen.app.ui.PlayerStanding
import com.kennzeichen.app.ui.buildStandings
import com.kennzeichen.app.ui.formatFoundAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class Screen { STANDINGS, ADD_PLAYERS, INPUT, ALBUM, SCAN, SETTINGS }

sealed interface ScanResult {
    data class Success(
        val kennzeichen: KennzeichenEntity,
        val punkte: Int,
        val scanId: Long,
        val playerId: Long
    ) : ScanResult
    data class AlreadyScanned(val kennzeichen: String, val playerName: String, val foundAt: String) : ScanResult
    data class NotFound(val kennzeichen: String) : ScanResult
}

data class AlbumEntry(
    val kuerzel: String,
    val stadt: String,
    val bundesland: String,
    val punkte: Int,
    val fund: AlbumFund?,
    val facts: CodeFacts? = null
)

/** [playerColor] is null if the player has been deleted. */
data class AlbumFund(
    val scanId: Long,
    val playerId: Long,
    val playerName: String,
    val playerColor: Color?,
    val timestamp: Long
)

class MainViewModel(
    private val database: AppDatabase,
    punkte: Map<String, Int>,
    private val statistik: Map<String, CodeFacts>
) : ViewModel() {

    private val kennzeichenRepository = KennzeichenRepository(database, punkte)
    private val playerRepository = PlayerRepository(database)
    private val scannedRepository = ScannedRepository(database)

    /** null until the database has answered, so that the setup screen does not flash on start. */
    val standings: StateFlow<List<PlayerStanding>?> =
        combine(playerRepository.getAll(), scannedRepository.getAll(), ::buildStandings)
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * The whole catalog with its finds. Finds come from the scanned plates and not from
     * KennzeichenEntity.istGefunden, because re-seeding the catalog clears that flag.
     */
    val album: StateFlow<List<AlbumEntry>> =
        combine(kennzeichenRepository.getAll(), scannedRepository.getAll(), playerRepository.getAll()) { catalog, scans, players ->
            val scanByCode = scans.associateBy { it.kennzeichen }
            val playerById = buildStandings(players, scans).associateBy { it.id }
            catalog.map { entry ->
                val scan = scanByCode[entry.kuerzel]
                AlbumEntry(
                    kuerzel = entry.kuerzel,
                    stadt = entry.stadt,
                    bundesland = entry.bundesland,
                    punkte = scan?.punkte ?: kennzeichenRepository.calculatePunkte(entry),
                    fund = scan?.let {
                        val player = playerById[it.playerId]
                        AlbumFund(it.id, it.playerId, player?.name ?: UNKNOWN_PLAYER, player?.color, it.timestamp)
                    },
                    facts = statistik[entry.kuerzel]
                )
            }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var screen by mutableStateOf(Screen.STANDINGS)
    var selectedPlayerId by mutableStateOf<Long?>(null)
        private set
    var inputText by mutableStateOf("")
    var scanResult by mutableStateOf<ScanResult?>(null)
        private set

    /** The plate was just filled by the camera: the keyboard stays closed so that it can be checked. */
    var filledByCamera by mutableStateOf(false)
        private set

    private var submitting = false
    private var undoing = false
    private var undoneAt = 0L

    fun addPlayers(names: List<String>) {
        viewModelScope.launch {
            names.forEach { playerRepository.createPlayer(it) }
            screen = Screen.STANDINGS
        }
    }

    fun deletePlayer(id: Long) {
        viewModelScope.launch { playerRepository.deletePlayer(id) }
    }

    fun startInput(playerId: Long) {
        selectedPlayerId = playerId
        inputText = ""
        filledByCamera = false
        screen = Screen.INPUT
    }

    fun openScanner() {
        filledByCamera = false
        screen = Screen.SCAN
    }

    /** Only fills the plate; the player checks it and submits it. */
    fun onPlateScanned(code: String) {
        // a frame can still arrive while the scanner fades out after going back
        if (screen != Screen.SCAN) return
        inputText = code
        filledByCamera = true
        screen = Screen.INPUT
    }

    fun onKennzeichenInput(kennzeichen: String) {
        val cleaned = kennzeichen.trim().uppercase(Locale.GERMANY)
        val playerId = selectedPlayerId ?: return
        // a double tap must not count the same plate twice
        if (cleaned.isEmpty() || submitting) return
        // the second tap of a double tap on "Rückgängig" can land on "Eintragen" and count the plate again
        if (SystemClock.elapsedRealtime() - undoneAt < UNDO_TAP_GUARD_MS) return
        submitting = true
        viewModelScope.launch {
            try {
                scanResult = scan(cleaned, playerId)
            } finally {
                submitting = false
            }
        }
    }

    private suspend fun scan(code: String, playerId: Long): ScanResult {
        // duplicates are reported but cost no points
        database.scannedKennzeichenDao().getByKennzeichenSync(code)?.let { earlier ->
            val name = database.playerDao().getByIdSync(earlier.playerId)?.name ?: UNKNOWN_PLAYER
            return ScanResult.AlreadyScanned(code, name, formatFoundAt(earlier.timestamp))
        }
        val entry = database.kennzeichenDao().getByKuerzelSync(code) ?: return ScanResult.NotFound(code)
        val punkte = kennzeichenRepository.calculatePunkte(entry)
        val scanId = scannedRepository.addScanned(code, playerId, punkte)
        kennzeichenRepository.markAsFound(code, System.currentTimeMillis(), null, null)
        playerRepository.addPoints(playerId, punkte)
        return ScanResult.Success(entry, punkte, scanId, playerId)
    }

    /** Takes back a new find and returns to the input of the same player with the code to correct it. */
    fun undo(result: ScanResult.Success) {
        // the old page is still on screen while it fades out
        if (undoing || scanResult != result) return
        undoing = true
        viewModelScope.launch {
            try {
                scannedRepository.undo(result.scanId, result.playerId)
                // the player may have moved on in the meantime
                if (scanResult == result) {
                    undoneAt = SystemClock.elapsedRealtime()
                    selectedPlayerId = result.playerId
                    inputText = result.kennzeichen.kuerzel
                    filledByCamera = false
                    screen = Screen.INPUT
                    scanResult = null
                }
            } finally {
                undoing = false
            }
        }
    }

    /** Strikes a find from the album; whoever found it loses the points it gave. */
    fun removeFind(fund: AlbumFund) {
        viewModelScope.launch { scannedRepository.undo(fund.scanId, fund.playerId) }
    }

    /** Deletes all finds and points and returns to the player list, where everyone is back at zero. */
    fun resetProgress() {
        viewModelScope.launch {
            scannedRepository.resetProgress()
            screen = Screen.STANDINGS
        }
    }

    fun dismissScanResult(next: Screen) {
        scanResult = null
        inputText = ""
        filledByCamera = false
        screen = next
    }

    private companion object {
        const val UNKNOWN_PLAYER = "Jemand"
        const val UNDO_TAP_GUARD_MS = 500L
    }
}
