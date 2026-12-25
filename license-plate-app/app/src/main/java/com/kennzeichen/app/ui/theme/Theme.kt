package com.kennzeichen.app.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kennzeichen.app.R

/** Traffic sign colors, close to the RAL shades used on German roads. */
object SignColors {
    val Blue = Color(0xFF00588C)
    val Yellow = Color(0xFFF7B500)
    val White = Color(0xFFF4F3EE)
    val Black = Color(0xFF1E1E1E)
    val Red = Color(0xFFB81D13)
    val EuBlue = Color(0xFF003A8C)
}

/** D-DIN (SIL OFL 1.1, see assets/licenses): a free font modelled on the lettering of German road signs. */
val SignFont = FontFamily(Font(R.font.ddin_condensed_bold, FontWeight.Bold))
private val TextFont = FontFamily(Font(R.font.ddin_bold, FontWeight.Bold))

/** Day or night on the road. [toggle] is what a tap on the sun or the moon does. */
class DayNight(val night: Boolean, val toggle: () -> Unit)

val LocalDayNight = staticCompositionLocalOf { DayNight(false) {} }

private val NightColors = darkColorScheme(
    primary = SignColors.Yellow,
    onPrimary = SignColors.Black,
    background = Color(0xFF26251F),
    onBackground = Color(0xFFEDE8DA),
    surface = Color(0xFF34332C),
    onSurface = Color(0xFFEDE8DA),
    surfaceVariant = Color(0xFF45433A),
    onSurfaceVariant = Color(0xFFB9B29C),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF858069),
    error = Color(0xFFFF8F80),
    onError = SignColors.Black
)

private val DayColors = lightColorScheme(
    primary = SignColors.Blue,
    onPrimary = SignColors.White,
    background = Color(0xFFEFE9DA),
    onBackground = SignColors.Black,
    surface = SignColors.White,
    onSurface = SignColors.Black,
    surfaceVariant = Color(0xFFDDD5C0),
    onSurfaceVariant = Color(0xFF635C48),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF8F866C),
    error = SignColors.Red,
    onError = Color.White
)

private fun sign(size: Int) =
    TextStyle(fontFamily = SignFont, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.15f).sp)

private fun text(size: Int) =
    TextStyle(fontFamily = TextFont, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.35f).sp)

private val RoadTypography = Typography(
    displaySmall = sign(48),
    headlineLarge = sign(40),
    headlineMedium = sign(33),
    headlineSmall = sign(28),
    titleLarge = sign(26),
    titleMedium = sign(21),
    bodyLarge = text(17),
    bodyMedium = text(15),
    labelLarge = sign(20)
)

private val RoadShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp)
)

/** Follows the system until the player taps the sun or the moon; that choice is remembered. */
@Composable
fun RoadTripTheme(content: @Composable () -> Unit) {
    val prefs = LocalContext.current.let { remember { it.getSharedPreferences("look", Context.MODE_PRIVATE) } }
    val system = isSystemInDarkTheme()
    var choice by remember { mutableStateOf(if (prefs.contains(NIGHT)) prefs.getBoolean(NIGHT, false) else null) }
    val night = choice ?: system
    val dayNight = remember(night, system) {
        DayNight(night) {
            // back to what the system uses means: follow the system again
            choice = (!night).takeIf { it != system }
            prefs.edit().apply { choice?.let { putBoolean(NIGHT, it) } ?: remove(NIGHT) }.apply()
        }
    }

    CompositionLocalProvider(LocalDayNight provides dayNight) {
        MaterialTheme(if (night) NightColors else DayColors, RoadShapes, RoadTypography, content)
    }
}

/** Dark or light status bar icons, whatever fits the background of the current screen. */
@Composable
fun StatusBarIcons(dark: Boolean) {
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

private const val NIGHT = "night"
