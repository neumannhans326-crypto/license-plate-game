package com.kennzeichen.app.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.kennzeichen.app.R
import com.kennzeichen.app.ui.theme.LocalSignTones
import com.kennzeichen.app.ui.theme.SignColors
import kotlin.math.cos
import kotlin.math.sin

// The sticker is drawn in its own units around (0, 0): yellow disc plus half of the white edge.
private const val DISC = 23f
private const val OUTER = 23.8f

private fun circleRect(radius: Float) = Rect(-radius, -radius, radius, radius)

/** Point at [radius] in the direction [angle] (radians, 0 = 3 o'clock, clockwise). */
private fun polar(radius: Float, angle: Float) = Offset(radius * cos(angle), radius * sin(angle))

/** Gear with eight teeth and a hole in the middle. */
private fun gearPath(radius: Float) = Path().apply {
    fillType = PathFillType.EvenOdd
    val teeth = 8
    val step = (Math.PI * 2 / teeth).toFloat()
    val inner = radius * 0.76f
    // corners of one tooth: distance and angle as a share of the step between teeth
    val tooth = listOf(inner to -0.34f, radius to -0.19f, radius to 0.19f, inner to 0.34f)
    repeat(teeth) { i ->
        val middle = i * step - (Math.PI / 2).toFloat()
        tooth.forEachIndexed { j, (distance, share) ->
            val p = polar(distance, middle + share * step)
            if (i == 0 && j == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
    }
    close()
    addOval(circleRect(radius * 0.33f))
}

/**
 * Round inspection sticker with a gear, the way into the settings. The numbers are only decoration: they
 * are painted on the canvas, so they ignore the font size and are not read out.
 */
@Composable
fun SettingsSticker(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shade = LocalSignTones.current.shade
    val context = LocalContext.current
    val font = remember(context) { ResourcesCompat.getFont(context, R.font.ddin_condensed_bold) }

    Box(
        modifier
            .size(48.dp)
            .drawWithCache {
                val unit = 46.dp.toPx() / (OUTER * 2)
                val middle = Offset(size.width / 2, size.height / 2)

                val edge = lerp(SignColors.White, Color.Black, shade)
                val yellow = lerp(SignColors.Yellow, Color.Black, shade * 0.7f)
                val black = SignColors.Black

                // black field that marks the number at the top
                val field = Path().apply {
                    arcTo(circleRect(21.3f), -105f, 30f, true)
                    arcTo(circleRect(12.6f), -75f, -30f, false)
                    close()
                }
                val gear = gearPath(9.6f)
                val gearEdge = Stroke(9.6f * 0.08f, join = StrokeJoin.Round)
                val rim = Stroke(0.9f)

                val paint = android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.SUBPIXEL_TEXT_FLAG
                ).apply {
                    typeface = font
                    textSize = 6.8f * unit
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                // 1 to 12 like on a clock face
                val numbers = (1..12).map { it to polar(17f * unit, ((it - 3) * Math.PI / 6).toFloat()) }

                onDrawBehind {
                    drawCircle(Color.Black.copy(alpha = 0.3f), OUTER * unit, middle + Offset(1.2f * unit, 2.5f * unit))

                    withTransform({ translate(middle.x, middle.y) }) {
                        withTransform({ scale(unit, unit, Offset.Zero) }) {
                            drawCircle(yellow, DISC, Offset.Zero)
                            drawCircle(edge, DISC, Offset.Zero, style = Stroke(1.6f))
                            drawCircle(black, 21.3f, Offset.Zero, style = rim)
                            drawPath(field, black)
                            drawCircle(black, 12.3f, Offset.Zero, style = rim)
                            drawPath(gear, black)
                            drawPath(gear, black, style = gearEdge)
                        }
                        drawIntoCanvas { canvas ->
                            numbers.forEach { (number, at) ->
                                paint.color = (if (number == 12) yellow else black).toArgb()
                                canvas.nativeCanvas.drawText("$number", at.x, at.y + 2.4f * unit, paint)
                            }
                        }
                    }

                    // gloss on the upper left, stays where the light comes from
                    val gloss = 22f * unit
                    drawArc(
                        Color.White.copy(alpha = 0.55f * (1f - shade)), -177f, 45f, useCenter = false,
                        topLeft = middle - Offset(gloss, gloss), size = Size(gloss * 2, gloss * 2),
                        style = Stroke(2.2f * unit, cap = StrokeCap.Round)
                    )
                }
            }
    ) {
        // on top of the drawing: round ripple without cutting off the shadow
        Box(
            Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = "Einstellungen" }
        )
    }
}
