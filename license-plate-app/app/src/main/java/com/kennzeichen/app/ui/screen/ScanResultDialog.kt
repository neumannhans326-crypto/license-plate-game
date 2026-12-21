package com.kennzeichen.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kennzeichen.app.ui.component.PrimaryButton

@Composable
fun ScanResultDialog(
    result: MainViewModel.ScanResult,
    onDismiss: () -> Unit,
    onWikipedia: () -> Unit
) {
    val isSuccess = result.type is MainViewModel.ScanResult.ScanResultType.Success
    val isAlreadyScanned = result.type is MainViewModel.ScanResult.ScanResultType.AlreadyScanned
    val isNotFound = result.type is MainViewModel.ScanResult.ScanResultType.NotFound

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when {
                    isSuccess -> "Kennzeichen erfasst! 🎉"
                    isAlreadyScanned -> "Bereits erfasst"
                    isNotFound -> "Nicht gefunden"
                    else -> "Ergebnis"
                },
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = when {
                    isSuccess -> MaterialTheme.colorScheme.primary
                    isAlreadyScanned -> MaterialTheme.colorScheme.tertiary
                    isNotFound -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isSuccess && result.kennzeichenEntity != null) {
                    val kennzeichen = result.kennzeichenEntity
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = kennzeichen.kuerzel,
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "+${result.punkte} Punkte",
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = result.info,
                                fontSize = 16.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                } else if (isAlreadyScanned) {
                    Text(
                        text = "\"${result.kennzeichen}\" wurde von ${result.playerName} um ${result.time} bereits erfasst.",
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                } else if (isNotFound) {
                    Text(
                        text = "Das Kennzeichen \"${result.kennzeichen}\" ist nicht in der Datenbank.\nPrüfe die Schreibweise oder es ist ein sehr neues Kennzeichen.",
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        },
        confirmButton = {
            if (isSuccess) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            onWikipedia()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = "Wikipedia öffnen",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Wikipedia", fontSize = 16.sp)
                        }
                    }
                    PrimaryButton(
                        text = "OK",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                PrimaryButton(
                    text = "OK",
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    )
}
