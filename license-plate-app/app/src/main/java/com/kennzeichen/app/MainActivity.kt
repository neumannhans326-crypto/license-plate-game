package com.kennzeichen.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kennzeichen.app.data.database.AppDatabase
import com.kennzeichen.app.data.repository.DataLoader
import com.kennzeichen.app.data.repository.GermanyMap
import com.kennzeichen.app.ui.screen.AlbumScreen
import com.kennzeichen.app.ui.screen.KennzeichenInputScreen
import com.kennzeichen.app.ui.screen.MainViewModel
import com.kennzeichen.app.ui.screen.PlateScanScreen
import com.kennzeichen.app.ui.screen.PlayerSelectionScreen
import com.kennzeichen.app.ui.screen.PlayerSetupScreen
import com.kennzeichen.app.ui.screen.ScanResult
import com.kennzeichen.app.ui.screen.ScanResultScreen
import com.kennzeichen.app.ui.screen.Screen
import com.kennzeichen.app.ui.screen.SettingsScreen
import com.kennzeichen.app.ui.theme.RoadTripTheme
import com.kennzeichen.app.ui.viewmodel.PlayerSetupViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val database: AppDatabase by lazy { (application as KennzeichenApplication).getDatabase() }

    private val viewModel: MainViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                DataLoader(applicationContext).let { MainViewModel(database, it.loadPunkte(), it.loadStatistik()) } as T
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoadTripTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    KennzeichenAppScreen(viewModel = viewModel)
                }
            }
        }
        loadInitialData()
        // ready before the first find
        lifecycleScope.launch { GermanyMap.load(applicationContext) }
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

/** What is on screen right now; the animation keeps the old one while it slides out. */
private data class Page(val screen: Screen, val result: ScanResult?)

@Composable
fun KennzeichenAppScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val setupViewModel: PlayerSetupViewModel = viewModel()
    val standings = viewModel.standings.collectAsState().value ?: return
    val album by viewModel.album.collectAsState()
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    val screen = if (standings.isEmpty()) Screen.ADD_PLAYERS else viewModel.screen
    AnimatedContent(
        targetState = Page(screen, viewModel.scanResult),
        transitionSpec = {
            fadeIn(tween(200)) togetherWith fadeOut(tween(200))
        },
        label = "page"
    ) { page ->
        val player = standings.find { it.id == viewModel.selectedPlayerId }
        when {
            page.result != null -> ScanResultScreen(
                result = page.result,
                onContinue = { viewModel.dismissScanResult(Screen.INPUT) },
                onStandings = { viewModel.dismissScanResult(Screen.STANDINGS) },
                onWikipedia = { openWikipedia(context, it) },
                onUndo = viewModel::undo
            )
            page.screen == Screen.ADD_PLAYERS -> PlayerSetupScreen(
                viewModel = setupViewModel,
                existingPlayers = standings.size,
                onStartGame = viewModel::addPlayers,
                onBack = if (standings.isEmpty()) null else ({ viewModel.screen = Screen.STANDINGS })
            )
            page.screen == Screen.ALBUM -> AlbumScreen(
                entries = album,
                onBack = { viewModel.screen = Screen.STANDINGS },
                onWikipedia = { openWikipedia(context, it) },
                onRemove = viewModel::removeFind
            )
            page.screen == Screen.SETTINGS -> SettingsScreen(
                onBack = { viewModel.screen = Screen.STANDINGS },
                onResetProgress = viewModel::resetProgress
            )
            page.screen == Screen.INPUT && player != null -> KennzeichenInputScreen(
                player = player,
                inputText = viewModel.inputText,
                onTextChange = { viewModel.inputText = it },
                onSubmit = { viewModel.onKennzeichenInput(viewModel.inputText) },
                onBack = { viewModel.screen = Screen.STANDINGS },
                onScan = if (hasCamera) viewModel::openScanner else null,
                openKeyboard = !viewModel.filledByCamera
            )
            page.screen == Screen.SCAN && player != null -> PlateScanScreen(
                codes = remember(album) { album.mapTo(HashSet()) { it.kuerzel } },
                onScanned = viewModel::onPlateScanned,
                onBack = { viewModel.screen = Screen.INPUT }
            )
            else -> PlayerSelectionScreen(
                standings = standings,
                foundCount = album.count { it.fund != null },
                totalCount = album.size,
                onPlayerClick = viewModel::startInput,
                onAddPlayer = {
                    setupViewModel.reset(1)
                    viewModel.screen = Screen.ADD_PLAYERS
                },
                onDeletePlayer = { id ->
                    // the last one leads back to an empty setup screen
                    if (standings.size == 1) setupViewModel.reset()
                    viewModel.screen = Screen.STANDINGS
                    viewModel.deletePlayer(id)
                },
                onOpenAlbum = { viewModel.screen = Screen.ALBUM },
                onOpenSettings = { viewModel.screen = Screen.SETTINGS }
            )
        }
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
