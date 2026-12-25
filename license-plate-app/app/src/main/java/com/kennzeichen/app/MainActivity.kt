package com.kennzeichen.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.kennzeichen.app.data.database.AppDatabase
import com.kennzeichen.app.data.repository.DataLoader
import com.kennzeichen.app.ui.screen.KennzeichenInputScreen
import com.kennzeichen.app.ui.screen.MainViewModel
import com.kennzeichen.app.ui.screen.PlayerSelectionScreen
import com.kennzeichen.app.ui.screen.PlayerSetupScreen
import com.kennzeichen.app.ui.screen.ScanResultDialog
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val database: AppDatabase by lazy { (application as KennzeichenApplication).getDatabase() }

    private val viewModel: MainViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                MainViewModel(database, DataLoader(applicationContext).loadPunkte()) as T
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    KennzeichenAppScreen(viewModel = viewModel)
                }
            }
        }
        loadInitialData()
    }

    /**
     * Seeds the Room database from the bundled CSV on first start and re-seeds it
     * whenever the app is upgraded to a version whose CSV contains more entries
     * than the database currently holds (e.g. v1.0.2 with the complete 736-code
     * catalog on top of an older v1.0.0/v1.0.1 install).
     */
    private fun loadInitialData() {
        lifecycleScope.launch {
            val loader = DataLoader(this@MainActivity)
            val kennzeichenList = loader.loadKennzeichenData()
            if (kennzeichenList.isEmpty()) return@launch
            val count = database.kennzeichenDao().getCountSync()
            if (count < kennzeichenList.size) {
                // stale or missing catalog: replace it with the current bundled one.
                // Player and scanned-plate data is kept.
                database.kennzeichenDao().deleteAll()
                database.kennzeichenDao().insertAll(kennzeichenList)
            }
        }
    }
}

@Composable
fun KennzeichenAppScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    var showSetup by remember { mutableStateOf(false) }
    var showKeyboard by remember { mutableStateOf(false) }

    val players by viewModel.players.collectAsState()
    val scanResult by viewModel.scanResult.collectAsState()
    val selectedPlayerId = viewModel.selectedPlayerId

    if (showSetup || players.isEmpty()) {
        PlayerSetupScreen(onStartGame = { names ->
            names.forEach { viewModel.addPlayer(it) }
            showSetup = false
        })
    } else if (showKeyboard) {
        val selectedPlayer = players.find { it.id == selectedPlayerId }
        KennzeichenInputScreen(
            selectedPlayerName = selectedPlayer?.name ?: "",
            inputText = viewModel.inputText,
            onTextChange = { viewModel.inputText = it },
            onSubmit = { viewModel.onKennzeichenInput(viewModel.inputText) },
            onBack = { showKeyboard = false }
        )
    } else {
        PlayerSelectionScreen(
            players = players,
            selectedPlayerId = selectedPlayerId,
            onPlayerClick = { id ->
                viewModel.selectPlayer(id)
                showKeyboard = true
            },
            onAddPlayer = { showSetup = true },
            onDeletePlayer = { id -> viewModel.deletePlayer(id) }
        )
    }

    scanResult?.let { result ->
        ScanResultDialog(
            result = result,
            onDismiss = { viewModel.dismissScanResult() },
            onWikipedia = {
                result.kennzeichenEntity?.let { entity ->
                    openWikipedia(context, entity.stadt)
                }
                viewModel.dismissScanResult()
            }
        )
    }
}

private fun openWikipedia(context: Context, query: String) {
    val encoded = Uri.encode(query.trim().replace(' ', '_'))
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://de.wikipedia.org/wiki/$encoded"))
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Kein Browser gefunden", Toast.LENGTH_SHORT).show()
    }
}
