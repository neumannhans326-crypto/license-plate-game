package com.kennzeichen.app.ui.component

import android.util.LruCache
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.theme.LocalDayNight
import kotlin.math.cos
import kotlin.math.sin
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
    drawRect(if (night) Color(0xFF1D2B40) else Color(0xFFEFE9DA))
    // soft light on the upper half of the page
    if (night) drawRect(
        Brush.radialGradient(
            listOf(Color(0xFFA9C4F5).copy(alpha = 0.10f), Color.Transparent),
            Offset(size.width * 0.55f, size.height * 0.2f), size.height * 0.55f
        )
    )
    repeat(1500) {
        val c = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
        val d = Offset(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f) * 9.dp.toPx()
        drawLine((if (night) Color(0xFFBBD0FF) else Color(0xFF7A6A42)).copy(alpha = random.nextFloat() * 0.07f), c, c + d, 0.8.dp.toPx())
    }
    // fold of the book
    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = if (night) 0.4f else 0.22f), Color.Transparent), endX = 18.dp.toPx()))
    // on dark cardboard the shadow alone is hard to see: light catches the page next to the fold
    if (night) drawRect(
        Brush.horizontalGradient(
            listOf(Color.Transparent, Color(0xFFA9C4F5).copy(alpha = 0.09f), Color.Transparent),
            startX = 14.dp.toPx(), endX = 30.dp.toPx()
        ),
        Offset(14.dp.toPx(), 0f), Size(16.dp.toPx(), size.height)
    )
}

/**
 * Low poly ball with a radius of one, y upwards, whose [colors] run from the shaded to the lit side. [ambient] is
 * the light of the shaded side from 0 to 1 and [noise] how much the triangles differ from each other.
 */
private fun litBall(parts: Int, colors: List<Color>, towardsLight: Vec, ambient: Float, noise: Float): List<Facet> {
    val random = Random(3)
    val ball = Ball(parts)
    // turned a little, so that no corner points straight at the viewer
    val points = ball.corners.map { p ->
        val x = p.x * cos(0.5f) - p.z * sin(0.5f)
        val z = p.x * sin(0.5f) + p.z * cos(0.5f)
        Vec(x, p.y * cos(0.35f) - z * sin(0.35f), p.y * sin(0.35f) + z * cos(0.35f))
    }
    return ball.faces.mapNotNull { (i, j, k) ->
        val a = points[i]; val b = points[j]; val c = points[k]
        val normal = (b - a).cross(c - a).unit()
        if (normal.z <= 0f) return@mapNotNull null
        val light = ambient + (1f - ambient) * normal.dot(towardsLight).coerceAtLeast(0f) + (random.nextFloat() - 0.5f) * noise
        val step = light.coerceIn(0f, 1f) * (colors.size - 1)
        val from = step.toInt().coerceAtMost(colors.size - 2)
        Facet(a, b, c, mix(colors[from], colors[from + 1], step - from).toArgb())
    }
}

private val SunBall by lazy {
    litBall(2, listOf(Color(0xFFE08A1E), Color(0xFFF6B838), Color(0xFFFFDC6E), Color(0xFFFFF8DC)), Sun, 0.32f, 0.12f)
}

/** The unlit side is almost as dark as the night sky. */
private val MoonBall by lazy {
    val light = Vec(0.72f, 0.6f, 0.35f).unit()
    litBall(3, listOf(Color(0xFF1B2738), Color(0xFF3A4A63), Color(0xFFCDC29F), Color(0xFFFFF9E6)), light, 0.02f, 0.1f)
}

/** Wide glow of the sun: almost white at the edge of the ball, which covers the inner 0.41 of it. */
private val SunGlow = arrayOf(
    0.3f to Color(0xFFFFF9DC), 0.45f to Color(0xD9FFEFA8), 0.65f to Color(0x66FFE590), 1f to Color(0x00FFE08A)
)
private val MoonGlow = arrayOf(0f to Color(0x55DCE6F5), 0.5f to Color(0x1ADCE6F5), 1f to Color(0x00DCE6F5))

/** Sun by day, moon by night. A tap switches between the two. */
@Composable
fun SunMoonButton(modifier: Modifier = Modifier) {
    val dayNight = LocalDayNight.current
    Spacer(
        modifier
            .size(72.dp)
            .semantics { contentDescription = if (dayNight.night) "Auf Tag umstellen" else "Auf Nacht umstellen" }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = dayNight.toggle
            )
            .drawWithCache {
                val night = dayNight.night
                val r = (if (night) 17.dp else 16.dp).toPx()
                val reach = if (night) size.minDimension / 2 else r / 0.414f
                // far enough down that the glow is not cut off at the upper edge of a scrolling screen
                val center = Offset(size.width / 2, maxOf(size.height / 2, reach))
                val glow = Brush.radialGradient(*(if (night) MoonGlow else SunGlow), center = center, radius = reach)
                val painter = FacetPainter()
                val facets = (if (night) MoonBall else SunBall).toMutableList()
                onDrawBehind {
                    drawCircle(glow, reach, center)
                    drawIntoCanvas { painter.draw(it.nativeCanvas, facets, center, r) }
                }
            }
    )
}
