package com.kennzeichen.app.ui.component

import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.SignColors
import kotlin.math.sin
import kotlin.random.Random

private data class PictureKey(val name: String, val width: Int, val height: Int, val night: Boolean)

/** The last few finished pictures (about 10 MB each), so that changing screens does not draw them again. */
private val pictures = LruCache<PictureKey, ImageBitmap>(3)

/**
 * Draws a detailed picture once into a bitmap and then only copies that bitmap. The thousands of
 * grass blades and grains cost nothing while scrolling, typing or changing screens.
 */
private fun Modifier.picture(name: String, night: Boolean, draw: DrawScope.(night: Boolean, random: Random) -> Unit) =
    drawWithCache {
        val width = size.width.toInt().coerceAtLeast(1)
        val height = size.height.toInt().coerceAtLeast(1)
        val key = PictureKey(name, width, height, night)
        val bitmap = pictures[key] ?: ImageBitmap(width, height).also {
            CanvasDrawScope().draw(this, layoutDirection, Canvas(it), Size(width.toFloat(), height.toFloat())) {
                draw(night, Random(4))
            }
            pictures.put(key, it)
        }
        onDrawBehind { drawImage(bitmap) }
    }

/** Sky, distant forest, a field and the grass verge the signs stand in. */
@Composable
fun Modifier.landscape(): Modifier = picture("landscape", LocalDayNight.current.night) { night, random ->
    val w = size.width
    val h = size.height
    val horizon = h * 0.76f
    val sky = if (night) listOf(Color(0xFF050912), Color(0xFF101B2E), Color(0xFF26364A))
    else listOf(Color(0xFF6FA3C8), Color(0xFFA9C8DA), Color(0xFFDDE6E6))
    drawRect(Brush.verticalGradient(sky, endY = horizon))
    if (night) {
        repeat(110) {
            val y = random.nextFloat()
            drawCircle(
                Color.White.copy(alpha = (0.25f + random.nextFloat() * 0.6f) * (1f - y * 0.8f)),
                (0.4f + random.nextFloat() * 0.7f).dp.toPx(),
                Offset(random.nextFloat() * w, y * horizon * 0.8f)
            )
        }
    } else {
        cloud(Offset(w * 0.2f, h * 0.09f), w * 0.2f, random)
        cloud(Offset(w * 0.72f, h * 0.55f), w * 0.26f, random)
        cloud(Offset(w * 0.08f, h * 0.62f), w * 0.2f, random)
    }

    val haze = if (night) Color(0xFF1B2838) else Color(0xFF9DB4B4)
    drawPath(ridge(horizon - h * 0.035f, h * 0.018f, 1.3f), haze)
    forest(horizon - h * 0.006f, h * 0.022f, if (night) Color(0xFF0E1620) else Color(0xFF5E7A62), random)
    forest(horizon + h * 0.004f, h * 0.014f, if (night) Color(0xFF0A1016) else Color(0xFF46633F), random)

    val field = if (night) listOf(Color(0xFF1A2119), Color(0xFF141B12)) else listOf(Color(0xFFC2B26A), Color(0xFFA69C52))
    drawRect(Brush.verticalGradient(field, startY = horizon, endY = h * 0.85f), Offset(0f, horizon))
    // plough lines run together at the horizon
    repeat(26) { i ->
        val x = (i - 12.5f) / 12.5f
        drawLine(
            Color.Black.copy(alpha = 0.08f),
            Offset(w / 2 + x * w * 0.7f, horizon),
            Offset(w / 2 + x * w * 2.4f, h * 0.86f),
            1.2.dp.toPx()
        )
    }
    grass(h * 0.835f, night, random)
}

private fun DrawScope.cloud(center: Offset, width: Float, random: Random) {
    repeat(16) {
        val dx = random.nextFloat() * 2f - 1f
        val r = width * (0.16f + 0.2f * (1f - dx * dx) * random.nextFloat() + 0.08f)
        val c = center + Offset(dx * width * 0.75f, (random.nextFloat() - 0.6f) * width * 0.16f)
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.34f), Color.Transparent), c, r), r, c)
    }
}

private fun DrawScope.ridge(y: Float, amplitude: Float, waves: Float) = Path().apply {
    moveTo(0f, size.height)
    for (i in 0..40) {
        val t = i / 40f
        lineTo(t * size.width, y - amplitude * (sin(t * waves * 6.28f) + 0.5f * sin(t * waves * 15f)))
    }
    lineTo(size.width, size.height)
    close()
}

private fun DrawScope.forest(base: Float, treeHeight: Float, color: Color, random: Random) {
    var x = -treeHeight
    while (x < size.width + treeHeight) {
        val r = treeHeight * (0.45f + random.nextFloat() * 0.5f)
        val c = Offset(x, base - r * 0.7f)
        drawCircle(lerp(color, Color.Black, random.nextFloat() * 0.18f), r, c)
        x += r * (0.5f + random.nextFloat() * 0.6f)
    }
}

private fun DrawScope.grass(top: Float, night: Boolean, random: Random) {
    val dark = if (night) Color(0xFF0E160B) else Color(0xFF3F5426)
    val light = if (night) Color(0xFF2B3A20) else Color(0xFF8AA04B)
    drawRect(Brush.verticalGradient(listOf(lerp(dark, light, 0.45f), dark), startY = top, endY = size.height), Offset(0f, top))
    val depth = size.height - top
    repeat(2600) { i ->
        // from back to front, blades get longer
        val t = i / 2600f
        val x = random.nextFloat() * size.width
        val y = top + depth * t
        val length = (4f + 17f * t).dp.toPx() * (0.6f + random.nextFloat() * 0.8f)
        val lean = (random.nextFloat() - 0.5f) * length * 0.8f
        drawLine(
            lerp(dark, light, random.nextFloat()),
            Offset(x, y + 2.dp.toPx()),
            Offset(x + lean, y - length),
            (0.7f + t * 1.1f).dp.toPx(),
            StrokeCap.Round
        )
    }
}

/** Asphalt with a worn center line. At night only the headlights light it up. */
@Composable
fun Modifier.asphalt(): Modifier = picture("asphalt", LocalDayNight.current.night) { night, random ->
    val w = size.width
    val h = size.height
    val base = if (night) Color(0xFF1D1E20) else Color(0xFF515356)
    drawRect(base)
    val lineTop = h * 0.9f
    val lineHeight = 13.dp.toPx()
    repeat(4) { i -> drawRect(SignColors.White.copy(alpha = if (night) 0.6f else 0.85f), Offset(w * (i * 0.42f - 0.2f), lineTop), Size(w * 0.25f, lineHeight)) }
    val grains = (w * h / (density * density) / 45f).toInt().coerceAtMost(9000)
    repeat(grains) {
        val bright = random.nextBoolean()
        drawCircle(
            (if (bright) Color.White else Color.Black).copy(alpha = random.nextFloat() * if (bright) 0.13f else 0.3f),
            (0.4f + random.nextFloat() * 0.9f).dp.toPx(),
            Offset(random.nextFloat() * w, random.nextFloat() * h)
        )
    }
    if (night) {
        val c = Offset(w / 2, h * 0.42f)
        drawRect(Brush.radialGradient(listOf(Color(0x38FFF0C8), Color.Transparent), c, h * 0.5f))
    }
}

/** Page of a sticker album. */
@Composable
fun Modifier.paper(): Modifier = picture("paper", LocalDayNight.current.night) { night, random ->
    drawRect(if (night) Color(0xFF26251F) else Color(0xFFEFE9DA))
    repeat(1500) {
        val c = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
        val d = Offset(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * 9.dp.toPx()
        drawLine((if (night) Color.White else Color(0xFF7A6A42)).copy(alpha = random.nextFloat() * 0.07f), c, c + d, 0.8.dp.toPx())
    }
    // fold of the book
    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent), endX = 18.dp.toPx()))
}

/** Sun by day, moon by night. A tap switches between the two. */
@Composable
fun SunMoonButton(modifier: Modifier = Modifier) {
    val dayNight = LocalDayNight.current
    Canvas(
        modifier
            .size(72.dp)
            .semantics { contentDescription = if (dayNight.night) "Auf Tag umstellen" else "Auf Nacht umstellen" }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = dayNight.toggle
            )
    ) {
        val r = 17.dp.toPx()
        val glow = size.minDimension / 2
        if (dayNight.night) {
            drawCircle(Brush.radialGradient(listOf(Color(0x66DCE6F5), Color.Transparent), center, glow), glow)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFF8F5E8), Color(0xFFCFCDC2)), center - Offset(r * 0.3f, r * 0.3f), r * 1.5f), r)
            listOf(Triple(-0.35f, -0.2f, 0.22f), Triple(0.3f, 0.25f, 0.27f), Triple(0.15f, -0.5f, 0.13f), Triple(-0.3f, 0.5f, 0.15f))
                .forEach { (x, y, s) -> drawCircle(Color(0x33706E66), r * s, center + Offset(x * r, y * r)) }
        } else {
            drawCircle(Brush.radialGradient(listOf(Color(0xCCFFF6D0), Color(0x55FFEFB0), Color.Transparent), center, glow), glow)
            drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFE79A)), center, r), r)
        }
    }
}
