package com.kennzeichen.app.ui.screen

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.data.database.KennzeichenEntity
import com.kennzeichen.app.ui.AppSettings
import com.kennzeichen.app.ui.Rarity
import com.kennzeichen.app.ui.component.ArrowSign
import com.kennzeichen.app.ui.component.Confetti
import com.kennzeichen.app.ui.component.InfoSign
import com.kennzeichen.app.ui.component.LicensePlate
import com.kennzeichen.app.ui.component.LimitSign
import com.kennzeichen.app.ui.component.OriginSign
import com.kennzeichen.app.ui.component.Roadside
import com.kennzeichen.app.ui.component.Sign
import com.kennzeichen.app.ui.component.fitPlateHeight
import com.kennzeichen.app.ui.theme.LocalSignTones
import kotlin.math.roundToInt

@Composable
fun ScanResultScreen(
    result: ScanResult,
    onContinue: () -> Unit,
    onStandings: () -> Unit,
    onWikipedia: (String) -> Unit,
    onUndo: (ScanResult.Success) -> Unit
) {
    BackHandler(onBack = onContinue)

    // Survives rotation, so vibration and animations only happen once per result.
    var celebrated by rememberSaveable(result) { mutableStateOf(false) }
    val fresh = remember(result) { !celebrated }
    val context = LocalContext.current
    val confettiOn = remember { AppSettings.confetti(context) }
    LaunchedEffect(result) {
        if (!celebrated) {
            vibrateFor(context, result)
            celebrated = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        Roadside {
            key(result) {
                when (result) {
                    is ScanResult.Success -> {
                        SuccessContent(result, fresh)
                        ArrowSign("Weiter suchen", onContinue)
                        ArrowSign("Zurück zur Spielerliste", onStandings, color = LocalSignTones.current.white, contentColor = LocalSignTones.current.onWhite)
                        ArrowSign(
                            "Wikipedia",
                            { onWikipedia(result.kennzeichen.stadt) },
                            color = LocalSignTones.current.blue,
                            contentColor = LocalSignTones.current.onBlue
                        )
                        UndoSign(result.kennzeichen.kuerzel) { onUndo(result) }
                    }
                    is ScanResult.AlreadyScanned -> {
                        AlreadyScannedContent(result, fresh)
                        ArrowSign("Weiter suchen", onContinue)
                        ArrowSign("Zurück zur Spielerliste", onStandings, color = LocalSignTones.current.white, contentColor = LocalSignTones.current.onWhite)
                    }
                    is ScanResult.NotFound -> {
                        NotFoundContent(result.kennzeichen, fresh)
                        ArrowSign("Nochmal eingeben", onContinue)
                    }
                }
            }
        }
        if (result is ScanResult.Success && fresh && confettiOn) {
            val confetti = Rarity.of(result.punkte).confetti
            if (confetti > 0) {
                key(result) { Confetti(confetti, Modifier.fillMaxSize()) }
            }
        }
    }
}

/** Small and last on the page, for a code that was typed or scanned wrongly. */
@Composable
private fun UndoSign(code: String, onClick: () -> Unit) {
    Sign(
        LocalSignTones.current.white,
        LocalSignTones.current.onWhite,
        Modifier.semantics { contentDescription = "Rückgängig, $code wieder entfernen" },
        onClick = onClick
    ) {
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 22.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text("Rückgängig", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SuccessContent(result: ScanResult.Success, fresh: Boolean) {
    val plate = result.kennzeichen
    val drop = remember { Animatable(if (fresh) 0f else 1f) }
    val count = remember { Animatable(if (fresh) 0f else result.punkte.toFloat()) }
    LaunchedEffect(Unit) {
        drop.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        count.animateTo(result.punkte.toFloat(), tween(1100, delayMillis = 250, easing = FastOutSlowInEasing))
    }

    FittedPlate(
        code = plate.kuerzel,
        modifier = Modifier.graphicsLayer {
            translationY = (drop.value - 1f) * 260.dp.toPx()
            rotationZ = (1f - drop.value) * -8f
        }
    )
    TownSign(plate)
    OriginSign(plate.kuerzel, plate.bundesland)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LimitSign(count.value.roundToInt().toString(), 140.dp)
        InfoSign(if (result.punkte == 1) "Punkt" else "Punkte")
    }
}

@Composable
private fun TownSign(plate: KennzeichenEntity) {
    Sign(LocalSignTones.current.yellow, LocalSignTones.current.onYellow, Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FittingText(
                plate.stadt,
                style = when {
                    plate.stadt.length > 40 -> MaterialTheme.typography.titleLarge
                    plate.stadt.length > 20 -> MaterialTheme.typography.headlineMedium
                    else -> MaterialTheme.typography.displaySmall
                },
                textAlign = TextAlign.Center
            )
            FittingText(
                if (plate.bundesland == "bundesweit") "Bundesweit" else plate.bundesland,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Text that shrinks just enough that no single word has to be broken apart. */
@OptIn(ExperimentalTextApi::class)
@Composable
internal fun FittingText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // lines may break after spaces, hyphens and slashes
        val widest = text.split(Regex("(?<=[ \\-/])")).maxOf {
            measurer.measure(AnnotatedString(it.trim()), style, softWrap = false, maxLines = 1).size.width
        }
        val scale = if (widest > constraints.maxWidth) constraints.maxWidth * 0.98f / widest else 1f
        Text(
            text.breakable(),
            style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AlreadyScannedContent(result: ScanResult.AlreadyScanned, fresh: Boolean) {
    val pop = remember { Animatable(if (fresh) 0.7f else 1f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }

    FittedPlate(
        code = result.kennzeichen,
        modifier = Modifier.graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        }
    )
    MessageSign("Schon gefunden", "${result.playerName} hat ${result.kennzeichen} ${result.foundAt} eingetragen.")
}

@Composable
private fun NotFoundContent(code: String, fresh: Boolean) {
    val shake = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (fresh) {
            shake.animateTo(0f, spring(dampingRatio = 0.2f, stiffness = 600f), initialVelocity = 900f)
        }
    }

    FittedPlate(
        code = code,
        modifier = Modifier.graphicsLayer { translationX = shake.value.dp.toPx() }
    )
    MessageSign("Kennzeichen unbekannt", "$code gibt es nicht in der Liste. Es zählen nur die Buchstaben vor den Plaketten.")
}

@Composable
private fun FittedPlate(code: String, modifier: Modifier = Modifier) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        LicensePlate(
            code = code,
            height = fitPlateHeight(code, maxWidth, 118.dp, seals = true),
            modifier = modifier,
            seals = true,
            fullWidth = true
        )
    }
}

@Composable
private fun MessageSign(title: String, message: String) {
    Sign(LocalSignTones.current.white, LocalSignTones.current.onWhite, Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FittingText(title, MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

/** Longer and stronger buzz for rarer plates. */
@Suppress("DEPRECATION")
private fun vibrateFor(context: Context, result: ScanResult) {
    if (!AppSettings.vibration(context)) return
    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
    if (!vibrator.hasVibrator()) return
    // pairs of pause and buzz in milliseconds
    val pattern = when (result) {
        is ScanResult.Success -> when (Rarity.of(result.punkte)) {
            Rarity.NORMAL -> longArrayOf(0, 60)
            Rarity.SELTEN -> longArrayOf(0, 80, 80, 80)
            Rarity.SUPER_SELTEN -> longArrayOf(0, 100, 70, 100, 70, 160)
            Rarity.EPISCH -> longArrayOf(0, 150, 80, 150, 80, 300)
            Rarity.LEGENDAER -> longArrayOf(0, 200, 80, 200, 80, 200, 120, 600)
        }
        is ScanResult.AlreadyScanned -> longArrayOf(0, 40, 100, 40)
        is ScanResult.NotFound -> longArrayOf(0, 120)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
    } else {
        vibrator.vibrate(pattern, -1)
    }
}

/** Android does not wrap German compounds after a hyphen or slash by itself; a zero width space allows it. */
internal fun String.breakable(): String = replace(Regex("[-/](?=\\p{L})"), "$0\u200B")
