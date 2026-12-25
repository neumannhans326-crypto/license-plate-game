package com.kennzeichen.app.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.LocalSignTones
import com.kennzeichen.app.ui.theme.SignColors
import com.kennzeichen.app.ui.theme.SignFont
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Embossed lettering of a plate. Sized in dp so that it always fits, whatever the system font size. */
@Composable
fun plateTextStyle(height: Dp, color: Color = SignColors.Black): TextStyle {
    val density = LocalDensity.current
    val size = with(density) { (height * 0.82f).toSp() }
    val relief = with(density) { (height * 0.014f).toPx() }
    return TextStyle(
        fontFamily = SignFont,
        fontWeight = FontWeight.Bold,
        fontSize = size,
        lineHeight = size,
        letterSpacing = size * 0.04f,
        color = color,
        shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(relief, relief), relief * 1.5f),
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
}

/** Plate height that keeps a code of this length within [width], at most [max]. */
fun fitPlateHeight(code: String, width: Dp, max: Dp, seals: Boolean = false): Dp =
    minOf(max, width / ((if (seals) 1.25f else 0.8f) + 0.47f * code.length))

/** Empty German plate: embossed black rim, blue EU strip and optionally both seals. */
@Composable
fun PlateFrame(
    height: Dp,
    modifier: Modifier = Modifier,
    seals: Boolean = false,
    shade: Float = LocalSignTones.current.shade,
    content: @Composable RowScope.() -> Unit
) {
    val night = LocalDayNight.current.night
    Row(
        modifier = modifier.height(height).drawWithContent {
            drawContent()
            if (shade > 0f) drawRoundRect(Color.Black.copy(alpha = shade), cornerRadius = CornerRadius(size.height * 0.11f))
        }.drawWithCache {
            val h = size.height
            val rim = h * 0.035f
            val corner = CornerRadius(h * 0.11f)
            val strip = h * 0.34f
            val film = if (night) Color(0xFFE3E1D8) else Color(0xFFF8F8F3)
            val face = Brush.verticalGradient(listOf(lerp(film, Color.White, 0.6f), film, lerp(film, Color.Black, 0.09f)))
            val blue = Brush.verticalGradient(listOf(lerp(SignColors.EuBlue, Color.White, 0.12f), SignColors.EuBlue))
            val outline = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, h, corner))
            }
            onDrawBehind {
                drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(h * 0.01f, h * 0.035f), size, corner)
                clipPath(outline) {
                    drawRect(face)
                    drawRect(blue, size = Size(strip, h))
                    stars(Offset(strip * 0.53f, h * 0.27f), h * 0.115f, h * 0.017f)
                }
                val inset = rim / 2
                drawRoundRect(
                    SignColors.Black, Offset(inset, inset), Size(size.width - rim, h - rim), corner, style = Stroke(rim)
                )
                // light catches the upper edge of the raised rim
                drawRoundRect(
                    Color.White.copy(alpha = 0.28f), Offset(rim * 0.35f, rim * 0.35f),
                    Size(size.width - rim * 0.7f, h - rim * 0.7f), corner, style = Stroke(rim * 0.22f)
                )
            }
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(height * 0.34f).fillMaxHeight().padding(bottom = height * 0.08f), Alignment.BottomCenter) {
            Text("D", style = plateTextStyle(height * 0.36f, Color.White))
        }
        content()
        if (seals) Seals(height)
    }
}

private fun DrawScope.stars(center: Offset, radius: Float, size: Float) = repeat(12) { i ->
    val angle = i * PI / 6
    drawCircle(SignColors.Yellow, size, center + Offset((cos(angle) * radius).toFloat(), (sin(angle) * radius).toFloat()))
}

/** Inspection sticker (yellow is the color for 2027) above a registration seal with a plain shield. */
@Composable
private fun Seals(height: Dp) {
    Canvas(Modifier.width(height * 0.42f).fillMaxHeight()) {
        val h = size.height
        val top = Offset(size.width * 0.42f, h * 0.28f)
        val r = h * 0.155f
        drawCircle(Color(0xFFF2CE1B), r, top)
        drawCircle(SignColors.Black, r, top, style = Stroke(h * 0.01f))
        drawCircle(SignColors.Black, r * 0.6f, top, style = Stroke(h * 0.008f))
        repeat(12) { i ->
            val a = i * PI / 6
            val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(SignColors.Black, top + dir * (r * 0.7f), top + dir * (r * 0.9f), h * if (i in 8..10) 0.03f else 0.01f)
        }
        val low = Offset(size.width * 0.42f, h * 0.69f)
        val s = h * 0.175f
        drawCircle(Brush.linearGradient(listOf(Color(0xFFF2F3F1), Color(0xFFB9BCBB)), low - Offset(s, s), low + Offset(s, s)), s, low)
        drawCircle(Color(0xFF6A6D6C), s, low, style = Stroke(h * 0.01f))
        val shield = Path().apply {
            moveTo(low.x - s * 0.45f, low.y - s * 0.55f)
            lineTo(low.x + s * 0.45f, low.y - s * 0.55f)
            lineTo(low.x + s * 0.45f, low.y)
            quadraticBezierTo(low.x + s * 0.4f, low.y + s * 0.45f, low.x, low.y + s * 0.65f)
            quadraticBezierTo(low.x - s * 0.4f, low.y + s * 0.45f, low.x - s * 0.45f, low.y)
            close()
        }
        drawPath(shield, Color.White)
        drawPath(shield, Color(0xFF4A4D4C), style = Stroke(h * 0.012f))
        drawLine(Color(0xFF4A4D4C), Offset(low.x - s * 0.45f, low.y - s * 0.1f), Offset(low.x + s * 0.45f, low.y - s * 0.1f), h * 0.01f)
    }
}

@Composable
fun LicensePlate(
    code: String,
    height: Dp,
    modifier: Modifier = Modifier,
    seals: Boolean = false,
    fullWidth: Boolean = false
) {
    PlateFrame(height, if (fullWidth) modifier.fillMaxWidth() else modifier, seals) {
        Box(
            (if (fullWidth) Modifier.weight(1f) else Modifier).padding(horizontal = height * 0.14f),
            contentAlignment = Alignment.Center
        ) {
            Text(text = code, maxLines = 1, softWrap = false, style = plateTextStyle(height))
        }
    }
}
