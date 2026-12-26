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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kennzeichen.app.ui.AppSettings
import com.kennzeichen.app.ui.component.ArrowSign
import com.kennzeichen.app.ui.component.Roadside
import com.kennzeichen.app.ui.component.Sign
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.LocalSignTones

/** The looks to choose from, with the value of [com.kennzeichen.app.ui.theme.DayNight.choice]. */
private val Looks = listOf("Automatisch" to null, "Tag" to false, "Nacht" to true)

/** Vibration, confetti and day or night on a blue road sign. Changes apply at once. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var vibration by remember { mutableStateOf(AppSettings.vibration(context)) }
    var confetti by remember { mutableStateOf(AppSettings.confetti(context)) }
    val dayNight = LocalDayNight.current

    BackHandler(onBack = onBack)

    Roadside {
        val tones = LocalSignTones.current
        Sign(tones.blue, tones.onBlue, Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp)) {
                    // the title must stay on one line, also on narrow phones and with large fonts
                    val density = LocalDensity.current
                    val size = with(density) { minOf(40.sp.toDp(), maxWidth / 7f).toSp() }
                    Text(
                        "Einstellungen",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = size, lineHeight = size * 1.15f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.fillMaxWidth().semantics { heading() }
                    )
                }
                Line(2.5f, tones.onBlue)

                SwitchRow("Vibration", vibration) {
                    vibration = it
                    AppSettings.setVibration(context, it)
                }
                Line(1f, tones.onBlue.copy(alpha = 0.35f))
                SwitchRow("Konfetti", confetti) {
                    confetti = it
                    AppSettings.setConfetti(context, it)
                }
                Line(1f, tones.onBlue.copy(alpha = 0.35f))

                Text(
                    "Aussehen",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp).semantics { heading() }
                )
                Column(Modifier.selectableGroup()) {
                    Looks.forEach { (name, choice) ->
                        LookRow(name, dayNight.choice == choice) { dayNight.choose(choice) }
                    }
                }
            }
        }

        ArrowSign("Zurück", onBack, color = tones.white, contentColor = tones.onWhite)
    }
}

@Composable
private fun Line(thickness: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(thickness.dp).background(color))
}

@Composable
private fun SwitchRow(name: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val tones = LocalSignTones.current
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 64.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        // the row does the toggling
        Switch(
            checked = checked,
            onCheckedChange = null,
            thumbContent = if (checked) {
                { Icon(Icons.Default.Check, contentDescription = null, Modifier.padding(3.dp), tint = tones.onWhite) }
            } else {
                null
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = tones.white,
                checkedTrackColor = tones.yellow,
                checkedBorderColor = tones.onBlue,
                uncheckedThumbColor = tones.onBlue,
                uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = tones.onBlue
            )
        )
    }
}

@Composable
private fun LookRow(name: String, selected: Boolean, onClick: () -> Unit) {
    val tones = LocalSignTones.current
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = tones.yellow, unselectedColor = tones.onBlue)
        )
        Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
    }
}
