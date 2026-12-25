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
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.theme.LocalDayNight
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
        val unit = minOf(w, h * 0.6f)
        cloud(Offset(w * 0.23f, h * 0.094f), unit * 0.42f, CloudShape.TOWER, 3, 0f, sky[0])
        cloud(Offset(w * 0.6f, h * 0.05f), unit * 0.17f, CloudShape.SMALL, 8, 0.12f, sky[0])
        cloud(Offset(w * 0.76f, h * 0.655f), unit * 0.5f, CloudShape.LONG, 5, 0.12f, sky[1])
        cloud(Offset(w * 0.12f, h * 0.7f), unit * 0.34f, CloudShape.TOWER, 12, 0.22f, sky[1])
        cloud(Offset(w * 0.47f, h * 0.715f), unit * 0.16f, CloudShape.SMALL, 6, 0.32f, sky[1])
    }

    val haze = if (night) Color(0xFF1B2838) else Color(0xFF9DB4B4)
    drawPath(ridge(horizon - h * 0.035f, h * 0.018f, 1.3f), haze)
    forest(horizon - h * 0.006f, h * 0.022f, if (night) Color(0xFF0E1620) else Color(0xFF5E7A62), random)
    forest(horizon + h * 0.004f, h * 0.014f, if (night) Color(0xFF0A1016) else Color(0xFF46633F), random)

    val field = if (night) listOf(Color(0xFF1A2119), Color(0xFF141B12)) else listOf(Color(0xFFC2B26A), Color(0xFFA69C52))
    drawRect(Brush.verticalGradient(field, startY = horizon, endY = h * 0.85f), Offset(0f, horizon))
    // stubble, denser towards the horizon
    repeat(1500) {
        val t = random.nextFloat()
        val y = horizon + (h * 0.845f - horizon) * t * t
        val length = (1f + 5f * t * t).dp.toPx()
        val x = random.nextFloat() * w
        val shade = if (random.nextBoolean()) Color.Black else Color(0xFFFFF0B0)
        drawLine(shade.copy(alpha = if (night) 0.06f else 0.13f), Offset(x, y), Offset(x + length * 0.3f, y - length), 0.9.dp.toPx())
    }
    grass(h * 0.835f, night, random)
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

/**
 * Mixes two opaque colors. The lerp of Compose converts to another color space each time, which is
 * noticeable for the thousands of blades, leaves and triangles of the landscape.
 */
internal fun mix(from: Color, to: Color, amount: Float) = Color(
    red = from.red + (to.red - from.red) * amount,
    green = from.green + (to.green - from.green) * amount,
    blue = from.blue + (to.blue - from.blue) * amount
)

/** Edge of a forest. Every crown is a heap of leaves, lit from the upper right. */
private fun DrawScope.forest(base: Float, treeHeight: Float, color: Color, random: Random) {
    drawRect(mix(color, Color.Black, 0.35f), Offset(0f, base - treeHeight * 0.5f), Size(size.width, treeHeight * 0.55f))
    var x = -treeHeight
    while (x < size.width + treeHeight) {
        val r = treeHeight * (0.4f + random.nextFloat() * 0.45f)
        val c = Offset(x, base - r * (0.75f + random.nextFloat() * 0.3f))
        val leaves = mix(color, if (random.nextBoolean()) Color.Black else Color(0xFF9A9A4A), random.nextFloat() * 0.16f)
        repeat(34) { i ->
            val t = i / 34f
            // from the dark lower left to the bright upper right
            val dx = (random.nextFloat() * 2f - 1f) * 0.85f
            val dy = (random.nextFloat() * 2f - 1f) * 0.85f
            if (dx * dx + dy * dy < 0.85f) {
                val light = ((dx - dy) * 0.5f + t - 0.5f).coerceIn(-0.6f, 0.6f)
                drawCircle(
                    if (light > 0) mix(leaves, Color.White, light * 0.22f) else mix(leaves, Color.Black, -light * 0.55f),
                    r * (0.16f + random.nextFloat() * 0.2f), c + Offset(dx * r, dy * r)
                )
            }
        }
        x += r * (0.45f + random.nextFloat() * 0.5f)
    }
}

/** Shades of one meadow: shadow between the blades, usual greens and a few dry stalks. */
internal class GrassColors(night: Boolean) {
    val shadow = if (night) Color(0xFF070B07) else Color(0xFF26351A)
    private val greens = (if (night) listOf(0xFF1A2616, 0xFF22301B, 0xFF1D2A20, 0xFF2A3822)
    else listOf(0xFF5B7A33, 0xFF6E8C3C, 0xFF4E6E34, 0xFF86A04A)).map { Color(it) }
    private val dry = if (night) Color(0xFF38392A) else Color(0xFFB9AE6C)
    val average = greens[0]

    fun pick(random: Random) = if (random.nextFloat() < 0.06f) dry else greens.random(random)
}

/** One bent blade that gets thinner towards its tip. */
internal fun DrawScope.blade(foot: Offset, length: Float, lean: Float, width: Float, color: Color) {
    val tip = Offset(foot.x + lean, foot.y - length)
    val bendX = foot.x + lean * 0.15f
    val bendY = foot.y - length * 0.62f
    drawPath(
        Path().apply {
            moveTo(foot.x - width / 2, foot.y)
            quadraticBezierTo(bendX - width * 0.45f, bendY, tip.x, tip.y)
            quadraticBezierTo(bendX + width * 0.45f, bendY, foot.x + width / 2, foot.y)
            close()
        },
        color
    )
}

private fun DrawScope.grass(top: Float, night: Boolean, random: Random) {
    val colors = GrassColors(night)
    val depth = size.height - top
    drawRect(Brush.verticalGradient(listOf(mix(colors.average, colors.shadow, 0.15f), colors.shadow), top, size.height), Offset(0f, top))
    // tufts from back to front, without visible rows; each one stands in its own shadow
    val tufts = 1500
    repeat(tufts) { i ->
        val t = i / tufts.toFloat()
        val near = t * t
        val y = top + depth * (0.35f * t + 0.8f * near) + (random.nextFloat() - 0.5f) * depth * 0.03f
        val x = (random.nextFloat() * 1.08f - 0.04f) * size.width
        val length = (4.5f + 38f * near).dp.toPx() * (0.65f + random.nextFloat() * 0.6f)
        val width = (0.9f + 2.9f * near).dp.toPx()
        val spread = length * 0.55f
        drawOval(colors.shadow.copy(alpha = 0.16f + 0.16f * t), Offset(x - spread, y - spread * 0.45f), Size(spread * 2f, spread * 0.7f))
        val tone = mix(colors.average, colors.pick(random), 0.45f + 0.55f * t)
        val blades = 4 + random.nextInt(3)
        repeat(blades) { k ->
            val side = k / (blades - 1f) * 2f - 1f
            val l = length * (0.65f + random.nextFloat() * 0.45f)
            blade(
                Offset(x + side * width * 1.7f, y + random.nextFloat() * width), l,
                l * (side * 0.42f + (random.nextFloat() - 0.35f) * 0.3f),
                width * (0.65f + random.nextFloat() * 0.6f),
                mix(tone, if (random.nextBoolean()) colors.shadow else Color.White, random.nextFloat() * 0.18f)
            )
        }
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
