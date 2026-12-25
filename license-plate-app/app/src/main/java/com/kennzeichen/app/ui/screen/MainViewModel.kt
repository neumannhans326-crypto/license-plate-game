package com.kennzeichen.app.ui.screen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kennzeichen.app.data.database.AppDatabase
import com.kennzeichen.app.data.database.KennzeichenEntity
import com.kennzeichen.app.data.database.PlayerEntity
import com.kennzeichen.app.data.repository.KennzeichenRepository
import com.kennzeichen.app.data.repository.PlayerRepository
import com.kennzeichen.app.data.repository.ScannedRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainViewModel(
    private val database: AppDatabase,
    punkte: Map<String, Int>
) : ViewModel() {

    private val kennzeichenRepository = KennzeichenRepository(database, punkte)
    private val playerRepository = PlayerRepository(database)
    private val scannedRepository = ScannedRepository(database)

    private val _players = MutableStateFlow<List<PlayerEntity>>(emptyList())
    val players = _players

    private val _selectedPlayerId = mutableStateOf<Long?>(null)
    var selectedPlayerId: Long?
        get() = _selectedPlayerId.value
        set(value) {
            _selectedPlayerId.value = value
        }

    private val _inputText = mutableStateOf("")
    var inputText: String
        get() = _inputText.value
        set(value) {
            _inputText.value = value
        }

    private val _scanResult = MutableStateFlow<ScanResult?>(null)
    val scanResult = _scanResult

    private val _lastScannedKennzeichen = MutableStateFlow<String?>(null)
    var lastScannedKennzeichen: String?
        get() = _lastScannedKennzeichen.value
        set(value) {
            _lastScannedKennzeichen.value = value
        }

    init {
        loadPlayers()
    }

    private fun loadPlayers() {
        viewModelScope.launch {
            playerRepository.getAll().collect { playerList ->
                _players.value = playerList
                val currentSelection = _selectedPlayerId.value
                if (playerList.none { it.id == currentSelection }) {
                    _selectedPlayerId.value = playerList.firstOrNull()?.id
                }
            }
        }
    }

    fun addPlayer(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val id = playerRepository.createPlayer(trimmed)
            if (id != -1L) {
                _selectedPlayerId.value = id
            }
        }
    }

    fun deletePlayer(id: Long) {
        viewModelScope.launch {
            playerRepository.deletePlayer(id)
        }
    }

    fun selectPlayer(id: Long) {
        _selectedPlayerId.value = id
    }

    fun onKennzeichenInput(kennzeichen: String) {
        val cleaned = kennzeichen.trim().uppercase(Locale.getDefault())
        if (cleaned.isEmpty()) return

        val selectedId = _selectedPlayerId.value ?: return

        viewModelScope.launch {
            // Duplikate erkennen (ohne Abzug) – wie im README beschrieben
            val existingScan = scannedRepository.isScanned(cleaned)
            if (existingScan) {
                val scannedEntity = database.scannedKennzeichenDao().getByKennzeichenSync(cleaned)
                val playerName = scannedEntity?.let { database.playerDao().getByIdSync(it.playerId)?.name } ?: "Jemand"
                val timeStr = scannedEntity?.let { formatTime(it.timestamp) } ?: "unbekannt"
                _scanResult.value = ScanResult.AlreadyScanned(playerName, timeStr, cleaned)
                return@launch
            }

            val kennzeichenEntity = database.kennzeichenDao().getByKuerzelSync(cleaned)
            if (kennzeichenEntity == null) {
                _scanResult.value = ScanResult.NotFound(cleaned)
                return@launch
            }

            val punkte = kennzeichenRepository.calculatePunkte(kennzeichenEntity)
            val info = kennzeichenRepository.getKennzeichenInfo(kennzeichenEntity)

            scannedRepository.addScanned(cleaned, selectedId, punkte)
            kennzeichenRepository.markAsFound(cleaned, System.currentTimeMillis(), null, null)
            playerRepository.addPoints(selectedId, punkte)

            _lastScannedKennzeichen.value = cleaned
            _scanResult.value = ScanResult.Success(kennzeichenEntity, punkte, info)
        }
    }

    fun dismissScanResult() {
        _scanResult.value = null
        _inputText.value = ""
    }

    private fun formatTime(timestampMillis: Long): String =
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMillis))

    data class ScanResult(
        val type: ScanResultType,
        val kennzeichenEntity: KennzeichenEntity? = null,
        val punkte: Int = 0,
        val info: String = "",
        val playerName: String = "",
        val time: String = "",
        val kennzeichen: String = ""
    ) {
        sealed class ScanResultType {
            object Success : ScanResultType()
            object AlreadyScanned : ScanResultType()
            object NotFound : ScanResultType()
        }

        companion object {
            fun Success(kennzeichenEntity: KennzeichenEntity, punkte: Int, info: String) =
                ScanResult(ScanResultType.Success, kennzeichenEntity, punkte, info)

            fun AlreadyScanned(playerName: String, time: String, kennzeichen: String) =
                ScanResult(ScanResultType.AlreadyScanned, playerName = playerName, time = time, kennzeichen = kennzeichen)

            fun NotFound(kennzeichen: String) =
                ScanResult(ScanResultType.NotFound, kennzeichen = kennzeichen)
        }
    }
}
