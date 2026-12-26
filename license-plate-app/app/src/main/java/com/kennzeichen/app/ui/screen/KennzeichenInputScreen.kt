package com.kennzeichen.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.PlayerStanding
import com.kennzeichen.app.ui.component.ArrowSign
import com.kennzeichen.app.ui.component.PlateFrame
import com.kennzeichen.app.ui.component.SunMoonButton
import com.kennzeichen.app.ui.component.LampHeight
import com.kennzeichen.app.ui.component.bumper
import com.kennzeichen.app.ui.component.rearWindow
import com.kennzeichen.app.ui.component.roadColor
import com.kennzeichen.app.ui.component.tailgate
import com.kennzeichen.app.ui.component.plateTextStyle
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.LocalSignTones
import com.kennzeichen.app.ui.theme.Outdoors
import com.kennzeichen.app.ui.theme.SignColors
import com.kennzeichen.app.ui.theme.StatusBarIcons

private val Muted = Color(0xFFC9C9C4)
private val PlateHeight = 118.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun KennzeichenInputScreen(
    player: PlayerStanding,
    inputText: String,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    onScan: (() -> Unit)?,
    openKeyboard: Boolean
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // focus the field right away so the system keyboard opens without a tap
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (openKeyboard) focusRequester.requestFocus() }
    // the cursor starts behind a code that is already on the plate, so that it can be corrected right away
    var typed by remember { mutableStateOf(TextFieldValue(inputText, TextRange(inputText.length))) }
    val fieldValue = if (typed.text == inputText) typed else TextFieldValue(inputText, TextRange(inputText.length))

    val submit = {
        if (inputText.isNotBlank()) {
            focusManager.clearFocus()
            keyboard?.hide()
            onSubmit()
        }
    }

    BackHandler(onBack = onBack)

    StatusBarIcons(dark = false)
    // little room for text (narrow phone or large font): use the smaller sign lettering
    val compact = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 320f

    // the code is typed onto the back of a car in the color of the player
    Outdoors {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(roadColor(LocalDayNight.current.night))
                // includes the keyboard, so the button stays reachable above it
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .rearWindow(player.color)
                    .statusBarsPadding()
                    .padding(start = 24.dp, end = 20.dp, bottom = 58.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClick = onBack)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text("‹ Spielerliste", style = MaterialTheme.typography.titleMedium, color = LocalSignTones.current.onBlue)
                    }
                    SunMoonButton()
                }
                Text(
                    "${player.name}, was steht drauf?",
                    style = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineMedium,
                    color = LocalSignTones.current.onBlue,
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .tailgate(player.color)
                    .padding(start = 14.dp, end = 14.dp, top = LampHeight + 18.dp, bottom = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                PlateFrame(height = PlateHeight, modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(), seals = true) {
                    BoxWithConstraints(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        // shrink long codes so that 7 letters also fit on narrow phones
                        val letters = maxOf(4, inputText.length)
                        val size = minOf(PlateHeight * 0.82f, maxWidth / (letters * 0.56f))
                        val fontSize = with(LocalDensity.current) { size.toSp() }
                        val style = plateTextStyle(PlateHeight).copy(
                            fontSize = fontSize,
                            lineHeight = fontSize,
                            letterSpacing = fontSize * 0.04f,
                            textAlign = TextAlign.Center
                        )
                        BasicTextField(
                            value = fieldValue,
                            onValueChange = {
                                val text = filterPlateInput(it.text)
                                typed = it.copy(text = text)
                                onTextChange(text)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            singleLine = true,
                            textStyle = style,
                            cursorBrush = SolidColor(SignColors.Black),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                autoCorrect = false,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            decorationBox = { field ->
                                Box(contentAlignment = Alignment.Center) {
                                    if (inputText.isEmpty()) {
                                        Text(
                                            "ABC",
                                            style = style.copy(color = Color(0xFFC4C7CF), shadow = null),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    field()
                                }
                            }
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 450.dp)
                    .bumper(player.color)
                    .padding(start = 16.dp, end = 16.dp, top = 38.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Nur die Buchstaben vor den Plaketten",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 36.dp)
                )
                EntrySigns(
                    canSubmit = inputText.isNotBlank(),
                    onSubmit = submit,
                    onScan = onScan?.let { scan ->
                        {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            scan()
                        }
                    }
                )
            }
        }
    }
}

/**
 * "Eintragen" and, with a camera, the secondary "Scannen". Side by side, so that the keyboard does not hide
 * the one below; on narrow screens "Scannen" goes underneath. "Eintragen" keeps its height either way.
 */
@Composable
private fun EntrySigns(canSubmit: Boolean, onSubmit: () -> Unit, onScan: (() -> Unit)?) {
    val tones = LocalSignTones.current
    val submit: @Composable (Modifier) -> Unit = { modifier ->
        ArrowSign("Eintragen", onSubmit, modifier, enabled = canSubmit)
    }
    val scan: @Composable (() -> Unit, Modifier) -> Unit = { onClick, modifier ->
        ArrowSign("Scannen", onClick, modifier, color = tones.white, contentColor = tones.onWhite)
    }
    BoxWithConstraints(Modifier.widthIn(max = 460.dp).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        when {
            onScan == null -> submit(Modifier)
            maxWidth >= 320.dp * LocalDensity.current.fontScale -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                submit(Modifier.weight(1f))
                scan(onScan, Modifier.weight(1f))
            }
            else -> Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                submit(Modifier)
                scan(onScan, Modifier)
            }
        }
    }
}

/**
 * Keeps only the characters valid for a license plate input:
 * A-Z and the German umlauts Ä, Ö, Ü, uppercased, max 7 characters.
 */
private fun filterPlateInput(input: String): String =
    input.uppercase()
        .filter { it in 'A'..'Z' || it == 'Ä' || it == 'Ö' || it == 'Ü' }
        .take(7)
