package com.kennzeichen.app.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.theme.LocalDayNight

/*
 * The back of a car, seen from close behind: window, tailgate with the plate and bumper. The three parts
 * are backgrounds for the content of the input screen and join without a gap.
 */

/** Height of the lamps above the recess in which the plate sits. */
val LampHeight = 58.dp

/** The road below the car. */
fun roadColor(night: Boolean) = if (night) Color(0xFF1B1D1F) else Color(0xFF7A7D7E)

private fun paint(color: Color, night: Boolean) = if (night) lerp(color, Color(0xFF05070A), 0.62f) else lerp(color, Color.Black, 0.1f)

private fun roundRect(rect: Rect, topRadius: Float, bottomRadius: Float) = Path().apply {
    addRoundRect(
        RoundRect(rect, CornerRadius(topRadius), CornerRadius(topRadius), CornerRadius(bottomRadius), CornerRadius(bottomRadius))
    )
}

/** Rear window with rubber seal, heating wires, headrests, a reflection of the sky and the wiper. */
@Composable
fun Modifier.rearWindow(color: Color): Modifier {
    val night = LocalDayNight.current.night
    return drawWithCache {
        val w = size.width
        val h = size.height
        val body = paint(color, night)
        val side = 12.dp.toPx()
        val lower = h - 20.dp.toPx()
        val seal = roundRect(Rect(side, -40.dp.toPx(), w - side, lower), 0f, 34.dp.toPx())
        val rim = 5.dp.toPx()
        val glass = roundRect(Rect(side + rim, -40.dp.toPx(), w - side - rim, lower - rim), 0f, 30.dp.toPx())
        val glassBrush = Brush.verticalGradient(
            if (night) listOf(Color(0xFF0A0E14), Color(0xFF131A23), Color(0xFF0B0E12))
            else listOf(Color(0xFF2B3B46), Color(0xFF3B4C55), Color(0xFF20292D))
        )
        val shine = Path().apply {
            moveTo(w * 0.5f, -10f); lineTo(w * 0.8f, -10f); lineTo(w * 0.46f, h); lineTo(w * 0.16f, h); close()
        }
        val shineBrush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = if (night) 0.05f else 0.17f), Color.White.copy(alpha = 0.02f)),
            Offset(w * 0.65f, 0f), Offset(w * 0.3f, h)
        )
        val seat = if (night) Color(0xFF05070A) else Color(0xFF151C20)
        val bodyBrush = Brush.verticalGradient(listOf(body, lerp(body, Color.White, 0.25f)), h - 50.dp.toPx(), h)
        onDrawBehind {
            drawRect(bodyBrush)
            drawPath(seal, Color(0xFF0D0F10))
            clipPath(glass) {
                drawRect(glassBrush)
                // headrests and rear seat
                listOf(0.27f, 0.73f).forEach { x ->
                    val head = Size(74.dp.toPx(), 60.dp.toPx())
                    drawRoundRect(seat, Offset(w * x - head.width / 2, lower - 66.dp.toPx()), head, CornerRadius(18.dp.toPx()))
                }
                drawRoundRect(seat, Offset(w * 0.06f, lower - 22.dp.toPx()), Size(w * 0.88f, 60.dp.toPx()), CornerRadius(16.dp.toPx()))
                var y = 34.dp.toPx()
                while (y < lower) {
                    drawLine(Color(0xFFB07A4A).copy(alpha = if (night) 0.12f else 0.2f), Offset(0f, y), Offset(w, y), 0.8.dp.toPx())
                    y += 15.dp.toPx()
                }
                drawPath(shine, shineBrush)
            }
            drawPath(glass, Color.White.copy(alpha = 0.1f), style = Stroke(1.dp.toPx()))
            // wiper at rest
            val pivot = Offset(w * 0.5f, h - 13.dp.toPx())
            val tip = Offset(w * 0.8f, lower - 13.dp.toPx())
            drawLine(Color(0xFF08090A), pivot, tip, 5.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFF34383A), pivot - Offset(0f, 1.dp.toPx()), tip - Offset(0f, 1.dp.toPx()), 1.dp.toPx(), StrokeCap.Round)
            drawLine(Color(0xFF08090A), Offset(w * 0.56f, lower - 8.dp.toPx()), Offset(w * 0.89f, lower - 14.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
            drawCircle(Color(0xFF111314), 8.dp.toPx(), pivot)
            drawCircle(Color(0xFF3B3F41), 4.dp.toPx(), pivot - Offset(1.dp.toPx(), 1.5.dp.toPx()))
        }
    }
}

/** Painted sheet metal with both lamps, a chrome strip and the recess for the plate below it. */
@Composable
fun Modifier.tailgate(color: Color): Modifier {
    val night = LocalDayNight.current.night
    return drawWithCache {
        val w = size.width
        val h = size.height
        val body = paint(color, night)
        val gloss = if (night) 0.12f else 0.4f
        // the upper edge reflects the sky, the part below the crease the ground
        val metal = Brush.verticalGradient(
            0f to lerp(body, Color.White, gloss), 0.07f to lerp(body, Color.White, gloss * 0.45f), 0.2f to body,
            0.62f to lerp(body, Color.Black, 0.12f), 1f to lerp(body, Color.Black, 0.3f)
        )
        val lamps = LampHeight.toPx()
        val recess = Rect(5.dp.toPx(), lamps + 6.dp.toPx(), w - 5.dp.toPx(), h - 8.dp.toPx())
        val recessPath = roundRect(recess, 10.dp.toPx(), 14.dp.toPx())
        val recessBrush = Brush.verticalGradient(
            0f to lerp(body, Color.Black, 0.72f), 0.25f to lerp(body, Color.Black, 0.45f), 1f to lerp(body, Color.Black, 0.22f),
            startY = recess.top, endY = recess.bottom
        )
        val lampWidth = (w * 0.27f).coerceAtMost(130.dp.toPx())
        val chrome = Brush.verticalGradient(
            listOf(Color(0xFFF2F4F5), Color(0xFF7D8588), Color(0xFFD6DADB), Color(0xFF52585A)).map { if (night) lerp(it, Color.Black, 0.55f) else it },
            lamps - 13.dp.toPx(), lamps
        )
        onDrawBehind {
            drawRect(metal)
            lamp(Rect(0f, 8.dp.toPx(), lampWidth, lamps - 6.dp.toPx()), left = true, night)
            lamp(Rect(w - lampWidth, 8.dp.toPx(), w, lamps - 6.dp.toPx()), left = false, night)
            // gaps between tailgate and body
            listOf(lampWidth + 5.dp.toPx(), w - lampWidth - 5.dp.toPx()).forEach { x ->
                drawLine(Color.Black.copy(alpha = 0.55f), Offset(x, 0f), Offset(x, lamps + 6.dp.toPx()), 1.6.dp.toPx())
                drawLine(Color.White.copy(alpha = gloss * 0.6f), Offset(x + 1.4.dp.toPx(), 0f), Offset(x + 1.4.dp.toPx(), lamps + 6.dp.toPx()), 0.8.dp.toPx())
            }
            drawPath(recessPath, recessBrush)
            drawPath(recessPath, Color.White.copy(alpha = gloss * 0.35f), style = Stroke(1.2.dp.toPx()))
            // chrome strip, with the two small lamps for the plate underneath
            val strip = Offset(lampWidth + 16.dp.toPx(), lamps - 13.dp.toPx())
            drawRoundRect(chrome, strip, Size(w - strip.x * 2, 13.dp.toPx()), CornerRadius(5.dp.toPx()))
            listOf(0.36f, 0.64f).forEach { x ->
                val c = Offset(w * x, recess.top + 3.dp.toPx())
                if (night) clipPath(recessPath) {
                    drawCircle(Brush.radialGradient(listOf(Color(0x99FFF1C9), Color.Transparent), c, 90.dp.toPx()), 90.dp.toPx(), c)
                }
                drawRoundRect(
                    if (night) Color(0xFFFFF6DC) else Color(0xFFC9CCCB),
                    c - Offset(11.dp.toPx(), 2.dp.toPx()), Size(22.dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx())
                )
            }
        }
    }
}

/** Tail lamp: red glass with an indicator and a reversing light on the inner side. Shines at night. */
private fun DrawScope.lamp(area: Rect, left: Boolean, night: Boolean) {
    val r = 13.dp.toPx()
    val outer = CornerRadius(3.dp.toPx())
    val inner = CornerRadius(r)
    val shape = Path().apply {
        addRoundRect(if (left) RoundRect(area, outer, inner, inner, outer) else RoundRect(area, inner, outer, outer, inner))
    }
    if (night) {
        val c = Offset(if (left) area.left + area.width * 0.3f else area.right - area.width * 0.3f, area.center.y)
        drawCircle(Brush.radialGradient(listOf(Color(0x59FF2A1A), Color.Transparent), c, area.width * 0.75f), area.width * 0.75f, c)
    }
    drawPath(shape, Color(0xFF14100F), style = Stroke(4.dp.toPx()))
    clipPath(shape) {
        val red = if (night) listOf(Color(0xFFFF5A40), Color(0xFFD3170E), Color(0xFF8C0B08)) else listOf(Color(0xFFD63A2C), Color(0xFFA81510), Color(0xFF6E0C0A))
        drawRect(Brush.verticalGradient(red, area.top, area.bottom), area.topLeft, area.size)
        // clear and amber glass on the inner third
        val clear = area.width * 0.3f
        val x = if (left) area.right - clear else area.left
        val half = area.height / 2
        drawRect(Brush.verticalGradient(listOf(Color(0xFFE2A24A), Color(0xFFB4701E)).dimBy(if (night) 0.6f else 0f), area.top, area.top + half), Offset(x, area.top), Size(clear, half))
        drawRect(Brush.verticalGradient(listOf(Color(0xFFE9ECEC), Color(0xFFA6ACAE)).dimBy(if (night) 0.6f else 0f), area.top + half, area.bottom), Offset(x, area.top + half), Size(clear, half))
        // ribs in the glass
        var rib = area.left
        while (rib < area.right) {
            drawLine(Color.White.copy(alpha = 0.09f), Offset(rib, area.top), Offset(rib, area.bottom), 1.dp.toPx())
            drawLine(Color.Black.copy(alpha = 0.12f), Offset(rib + 2.dp.toPx(), area.top), Offset(rib + 2.dp.toPx(), area.bottom), 1.dp.toPx())
            rib += 5.dp.toPx()
        }
        drawLine(Color(0x99200807), Offset(x + if (left) 0f else clear, area.top), Offset(x + if (left) 0f else clear, area.bottom), 1.5.dp.toPx())
        drawRoundRect(
            Color.White.copy(alpha = if (night) 0.12f else 0.32f),
            Offset(area.left + 4.dp.toPx(), area.top + 3.dp.toPx()), Size(area.width - 8.dp.toPx(), 7.dp.toPx()), CornerRadius(4.dp.toPx())
        )
    }
}

/** Painted upper edge of the bumper, then dark plastic, and below the car its shadow on the road. */
@Composable
fun Modifier.bumper(color: Color): Modifier {
    val night = LocalDayNight.current.night
    return drawWithCache {
        val w = size.width
        val body = paint(color, night)
        val gloss = if (night) 0.12f else 0.38f
        val painted = 30.dp.toPx()
        val plasticEnd = size.height.coerceAtMost(190.dp.toPx())
        val lip = Brush.verticalGradient(
            0f to lerp(body, Color.White, gloss), 0.3f to lerp(body, Color.White, gloss * 0.3f), 1f to lerp(body, Color.Black, 0.25f), endY = painted
        )
        val plastic = Brush.verticalGradient(
            listOf(Color(0xFF3A3D3F), Color(0xFF2B2D2F), Color(0xFF191A1B)).dimBy(if (night) 0.5f else 0f), painted, plasticEnd
        )
        val road = Brush.verticalGradient(
            0f to Color(0xFF0B0C0C), 0.25f to if (night) Color(0xFF131415) else Color(0xFF4C4F51), 1f to roadColor(night),
            startY = plasticEnd, endY = plasticEnd + 260.dp.toPx()
        )
        onDrawBehind {
            drawRect(road, Offset(0f, plasticEnd), Size(w, size.height - plasticEnd))
            drawRect(plastic, Offset(0f, painted), Size(w, plasticEnd - painted))
            drawRect(lip, Offset(0f, 0f), Size(w, painted))
            drawRect(Color.Black.copy(alpha = 0.75f), Offset(0f, 0f), Size(w, 2.5.dp.toPx()))
            drawRect(Color.Black.copy(alpha = 0.5f), Offset(0f, painted), Size(w, 2.dp.toPx()))
            // reflectors at both ends
            listOf(8.dp.toPx(), w - 44.dp.toPx()).forEach { x ->
                drawRoundRect(Color(0xFF7E120D), Offset(x, painted + 14.dp.toPx()), Size(36.dp.toPx(), 9.dp.toPx()), CornerRadius(2.dp.toPx()))
                drawRoundRect(Color(0x40FFFFFF), Offset(x, painted + 14.dp.toPx()), Size(36.dp.toPx(), 3.dp.toPx()), CornerRadius(2.dp.toPx()))
            }
        }
    }
}

private fun List<Color>.dimBy(amount: Float) = map { lerp(it, Color.Black, amount) }
