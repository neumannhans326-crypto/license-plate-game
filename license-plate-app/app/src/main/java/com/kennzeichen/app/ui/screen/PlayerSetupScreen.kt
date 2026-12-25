package com.kennzeichen.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kennzeichen.app.ui.MAX_PLAYERS
import com.kennzeichen.app.ui.PlayerColors
import com.kennzeichen.app.ui.component.ArrowSign
import com.kennzeichen.app.ui.component.PlayerBadge
import com.kennzeichen.app.ui.component.Roadside
import com.kennzeichen.app.ui.component.Sign
import com.kennzeichen.app.ui.theme.LocalSignTones
import com.kennzeichen.app.ui.theme.SignColors
import com.kennzeichen.app.ui.viewmodel.PlayerSetupViewModel

private const val MAX_NAME_LENGTH = 16

private val NeutralBadge = Color(0xFFB9BDBB)

@Composable
fun PlayerSetupScreen(
    viewModel: PlayerSetupViewModel,
    existingPlayers: Int,
    onStartGame: (List<String>) -> Unit,
    onBack: (() -> Unit)?
) {
    val playerNames by viewModel.playerNames.collectAsState()
    val focusManager = LocalFocusManager.current
    val maxSlots = MAX_PLAYERS - existingPlayers

    if (onBack != null) BackHandler(onBack = onBack)

    Roadside {
        TownSign()

        val tones = LocalSignTones.current
        Sign(tones.white, tones.onWhite, Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                playerNames.forEachIndexed { index, name ->
                    val last = index == playerNames.lastIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // the final color depends on the database id, so later additions start in grey
                        val badge = if (existingPlayers == 0) PlayerColors[index % PlayerColors.size] else NeutralBadge
                        PlayerBadge(badge, "${index + 1}")
                        TextField(
                            value = name,
                            onValueChange = { viewModel.updatePlayerName(index, it.take(MAX_NAME_LENGTH)) },
                            modifier = Modifier.weight(1f),
                            placeholder = {
                                Text("Name", style = MaterialTheme.typography.titleLarge, maxLines = 1)
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleLarge,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = if (last) ImeAction.Done else ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                onDone = { focusManager.clearFocus() }
                            ),
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = tones.onWhite,
                                unfocusedTextColor = tones.onWhite,
                                cursorColor = tones.onWhite,
                                selectionColors = TextSelectionColors(SignColors.Blue, SignColors.Blue.copy(alpha = 0.3f)),
                                focusedPlaceholderColor = tones.hint,
                                unfocusedPlaceholderColor = tones.hint,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = tones.onWhite,
                                unfocusedIndicatorColor = tones.onWhite
                            )
                        )
                        if (playerNames.size > 1) {
                            IconButton(onClick = { viewModel.removePlayer(index) }) {
                                Icon(Icons.Default.Close, contentDescription = "Feld entfernen", tint = tones.hint)
                            }
                        }
                    }
                }

                if (playerNames.size < maxSlots) {
                    TextButton(
                        onClick = { viewModel.addPlayer(maxSlots) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.textButtonColors(contentColor = tones.onWhite)
                    ) {
                        Text("+ Noch ein Kind", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        ArrowSign(
            text = if (existingPlayers == 0) "Losfahren" else "Hinzufügen",
            onClick = {
                focusManager.clearFocus()
                onStartGame(playerNames.map { it.trim() }.filter { it.isNotEmpty() })
            },
            enabled = playerNames.any { it.isNotBlank() }
        )

        if (onBack != null) {
            ArrowSign("Zurück", onBack, color = tones.white, contentColor = tones.onWhite)
        }
    }
}

/** Yellow town sign with the name of the game. */
@Composable
private fun TownSign() {
    val tones = LocalSignTones.current
    Sign(tones.yellow, tones.onYellow, Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp)) {
                // the title must stay on one line, also on narrow phones and with large fonts
                val density = LocalDensity.current
                val size = with(density) { minOf(40.sp.toDp(), maxWidth / 8f).toSp() }
                Text(
                    "Kennzeichen-Spiel",
                    style = MaterialTheme.typography.headlineLarge.copy(fontSize = size, lineHeight = size * 1.15f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .height(2.5.dp)
                    .background(tones.onYellow)
            )
            Text(
                "Wer fährt mit?",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }
    }
}
