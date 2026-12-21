package com.kennzeichen.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kennzeichen.app.ui.component.PrimaryButton
import com.kennzeichen.app.ui.component.PlayerNameInput
import com.kennzeichen.app.ui.viewmodel.PlayerSetupViewModel

@Composable
fun PlayerSetupScreen(
    onStartGame: (List<String>) -> Unit
) {
    val viewModel: PlayerSetupViewModel = viewModel()
    val playerNames by viewModel.playerNames.collectAsState()
    val focusManager = LocalFocusManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Kennzeichen-Spiel",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Text(
            text = "Namen der Mitspieler eingeben",
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            playerNames.forEachIndexed { index, name ->
                PlayerNameInput(
                    name = name,
                    index = index,
                    onNameChange = { newName ->
                        viewModel.updatePlayerName(index, newName)
                    },
                    onRemove = {
                        viewModel.removePlayer(index)
                    },
                    onNext = {
                        if (index == playerNames.size - 1) {
                            focusManager.clearFocus()
                        } else {
                            focusManager.moveFocus(FocusDirection.Down)
                        }
                    }
                )
            }
        }

        if (playerNames.size < 6) {
            PrimaryButton(
                text = "Spieler hinzufügen",
                onClick = { viewModel.addPlayer() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        PrimaryButton(
            text = "Spiel starten (${playerNames.count { it.isNotBlank() }} Spieler)",
            onClick = { onStartGame(playerNames.filter { it.isNotBlank() }) },
            enabled = playerNames.any { it.isNotBlank() }
        )
    }
}
