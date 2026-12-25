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
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.theme.LocalDayNight
import kotlin.random.Random

private data class PictureKey(val name: String, val width: Int, val height: Int, val night: Boolean)

/** The last few finished pictures (about 10 MB each), so that changing screens does not draw them again. */
private val pictures = LruCache<PictureKey, ImageBitmap>(3)

/**
 * Draws a detailed picture once into a bitmap and then only copies that bitmap. The thousands of
 * triangles and grains cost nothing while scrolling, typing or changing screens.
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

/** Colors of the sky, from top to horizon. */
internal val DaySky = listOf(Color(0xFF6FA3C8), Color(0xFFA9C8DA), Color(0xFFDDE6E6))
internal val NightSky = listOf(Color(0xFF050912), Color(0xFF101B2E), Color(0xFF26364A))

/** Sky, mountains, a forest edge, a field and the meadow the signs stand in. */
@Composable
fun Modifier.landscape(): Modifier = picture("landscape", LocalDayNight.current.night) { night, random ->
    val w = size.width
    val h = size.height
    val horizon = h * 0.76f
    val sky = if (night) NightSky else DaySky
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
    }

    mountains(horizon, night)
    field(horizon, night)
    trees(horizon, night)
    meadow(h * 0.835f, night)
}

/**
 * Mixes two opaque colors. The lerp of Compose converts to another color space each time, which is
 * noticeable for the thousands of triangles of the landscape.
 */
internal fun mix(from: Color, to: Color, amount: Float) = Color(
    red = from.red + (to.red - from.red) * amount,
    green = from.green + (to.green - from.green) * amount,
    blue = from.blue + (to.blue - from.blue) * amount
)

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
