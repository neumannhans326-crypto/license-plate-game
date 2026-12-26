package com.kennzeichen.app.ui.screen

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.MAX_PLAYERS
import com.kennzeichen.app.ui.PlayerStanding
import com.kennzeichen.app.ui.component.ArrowSign
import com.kennzeichen.app.ui.component.PlayerBadge
import com.kennzeichen.app.ui.component.Roadside
import com.kennzeichen.app.ui.component.SettingsSticker
import com.kennzeichen.app.ui.component.Sign
import com.kennzeichen.app.ui.theme.LocalSignTones

@Composable
fun PlayerSelectionScreen(
    standings: List<PlayerStanding>,
    foundCount: Int,
    totalCount: Int,
    onPlayerClick: (Long) -> Unit,
    onAddPlayer: () -> Unit,
    onDeletePlayer: (Long) -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    // little room for text (narrow phone or large font): use the smaller sign lettering
    val compact = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 320f

    Roadside {
        RankingSign(standings, compact, onPlayerClick, onDelete = { deleteId = it }, onOpenSettings = onOpenSettings)
        AlbumSign(foundCount, totalCount, compact, onOpenAlbum)
        if (standings.size < MAX_PLAYERS) {
            ArrowSign("Kind dazu", onAddPlayer, color = LocalSignTones.current.white, contentColor = LocalSignTones.current.onWhite)
        }
    }

    standings.firstOrNull { it.id == deleteId }?.let { player ->
        AlertDialog(
            onDismissRequest = { deleteId = null },
            title = { Text("${player.name} löschen?") },
            text = {
                Text("Alle Punkte von ${player.name} gehen verloren. Die gefundenen Kennzeichen bleiben im Album.")
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteId = null
                    onDeletePlayer(player.id)
                }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteId = null }) { Text("Abbrechen") }
            }
        )
    }
}

@Composable
private fun RankingSign(
    standings: List<PlayerStanding>,
    compact: Boolean,
    onPlayerClick: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onOpenSettings: () -> Unit
) {
    val tones = LocalSignTones.current
    Sign(tones.blue, tones.onBlue, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Spielerliste",
                    style = MaterialTheme.typography.headlineLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 22.dp, end = 4.dp, top = 12.dp, bottom = 8.dp)
                )
                // level with the lettering, inside the border line
                SettingsSticker(onOpenSettings, Modifier.padding(top = 4.dp, end = 10.dp))
            }
            // divider from border line to border line
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .height(2.5.dp)
                    .background(tones.onBlue)
            )
            Column(Modifier.padding(top = 6.dp)) {
                standings.forEach { player ->
                    key(player.id) {
                        RankingRow(
                            player = player,
                            compact = compact,
                            onClick = { onPlayerClick(player.id) },
                            onDelete = { onDelete(player.id) }
                        )
                    }
                }
            }
            Text(
                "Tippe auf deinen Namen, wenn du ein Kennzeichen siehst.",
                style = MaterialTheme.typography.bodyMedium,
                color = tones.onBlue.copy(alpha = 0.8f),
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 10.dp)
            )
        }
    }
}

@Composable
private fun RankingRow(
    player: PlayerStanding,
    compact: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val tones = LocalSignTones.current
    val points by animateIntAsState(player.punkte, tween(900), label = "points")
    val style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PlayerBadge(player.color, "${player.rang}")
        Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            // the leader is set in a yellow field, like an inset on a motorway sign
            val inset = if (player.istErster) {
                Modifier.background(tones.yellow, RoundedCornerShape(6.dp))
            } else {
                Modifier
            }
            Text(
                player.name,
                style = style,
                color = if (player.istErster) tones.onYellow else tones.onBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = inset.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Text("$points", style = style, textAlign = TextAlign.End, maxLines = 1)
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Default.Close,
                contentDescription = "${player.name} löschen",
                tint = tones.onBlue.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun AlbumSign(foundCount: Int, totalCount: Int, compact: Boolean, onClick: () -> Unit) {
    val style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge

    Sign(LocalSignTones.current.white, LocalSignTones.current.onWhite, Modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 22.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Sammelalbum",
                style = style,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text("$foundCount / $totalCount", style = style, maxLines = 1)
        }
    }
}
