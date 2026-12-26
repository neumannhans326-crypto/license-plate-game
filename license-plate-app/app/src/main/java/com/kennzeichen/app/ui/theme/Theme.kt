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

/**
 * Day or night on the road. [choice] is true for night, false for day and null to follow the system;
 * [choose] sets it. [toggle] is what a tap on the sun or the moon does.
 */
class DayNight(val night: Boolean, val choice: Boolean?, val choose: (Boolean?) -> Unit, val toggle: () -> Unit)

val LocalDayNight = staticCompositionLocalOf { DayNight(false, null, {}, {}) }

/**
 * Colors of the signs. By night they keep their colors, only darker: outdoors and in the detail dialog
 * of the album.
 */
class SignTones(
    val blue: Color, val onBlue: Color,
    val yellow: Color, val onYellow: Color,
    val white: Color, val onWhite: Color, val hint: Color,
    val disabled: Color, val onDisabled: Color,
    val red: Color, val metal: Color,
    /** How much plates and badges, which keep their colors, are darkened. */
    val shade: Float,
    /** How much darker than the middle the edge of a sign is by night. */
    val edge: Float
)

private val DaySigns = SignTones(
    blue = SignColors.Blue, onBlue = SignColors.White,
    yellow = SignColors.Yellow, onYellow = SignColors.Black,
    white = SignColors.White, onWhite = SignColors.Black, hint = Color(0xFF6B6B66),
    disabled = Color(0xFFC9CBC8), onDisabled = Color(0xFF8A8D8B),
    red = SignColors.Red, metal = Color(0xFFC3C8CA), shade = 0f, edge = 0.38f
)

private val NightSigns = SignTones(
    blue = Color(0xFF0B3450), onBlue = Color(0xFFC6D0D6),
    yellow = Color(0xFFA67A0C), onYellow = Color(0xFF100E08),
    white = Color(0xFFA4A49E), onWhite = Color(0xFF111111), hint = Color(0xFF41423D),
    disabled = Color(0xFF7B7C77), onDisabled = Color(0xFF4A4B47),
    red = Color(0xFF8F1A13), metal = Color(0xFF4B5054), shade = 0.36f, edge = 0.24f
)

val LocalSignTones = staticCompositionLocalOf { DaySigns }

/** Signs and plates in [content] get dark by night, like the ones standing outdoors. */
@Composable
fun Outdoors(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSignTones provides if (LocalDayNight.current.night) NightSigns else DaySigns, content = content)
}

private val NightColors = darkColorScheme(
    primary = SignColors.Yellow,
    onPrimary = SignColors.Black,
    // the album at night: blue ink cardboard, cream ink, a little gold
    secondary = Color(0xFFBFA970),
    background = Color(0xFF1D2B40),
    onBackground = Color(0xFFE9E1CB),
    surface = Color(0xFF283A56),
    onSurface = Color(0xFFE9E1CB),
    surfaceVariant = Color(0xFF344765),
    onSurfaceVariant = Color(0xFFBAC4D6),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF8291AD),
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

/** Follows the system until the player taps the sun or the moon or picks a look in the settings; that choice is remembered. */
@Composable
fun RoadTripTheme(content: @Composable () -> Unit) {
    val prefs = LocalContext.current.let { remember { it.getSharedPreferences("look", Context.MODE_PRIVATE) } }
    val system = isSystemInDarkTheme()
    var choice by remember { mutableStateOf(if (prefs.contains(NIGHT)) prefs.getBoolean(NIGHT, false) else null) }
    val night = choice ?: system
    val dayNight = remember(choice, system) {
        val choose = { picked: Boolean? ->
            choice = picked
            prefs.edit().apply { picked?.let { putBoolean(NIGHT, it) } ?: remove(NIGHT) }.apply()
        }
        // back to what the system uses means: follow the system again
        DayNight(night, choice, choose) { choose((!night).takeIf { it != system }) }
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
