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
import kotlin.math.PI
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
 * Low poly crescent with a radius of one, y upwards: two rings of flat triangles between the round edge and
 * the elliptic line of shadow, pointed at both ends and tilted so that the lit side faces up and to the right.
 */
private val Crescent: List<Facet> by lazy {
    val steps = 9
    val tilt = 25.0 * PI / 180
    val random = Random(11)
    // 0 is the line of shadow, 1 the round edge; a third of the disc is lit
    val rows = List(steps + 1) { i ->
        val t = PI * (i.toDouble() / steps - 0.5)
        listOf(0f, 0.55f, 1f).map { across ->
            val bend = if (across == 0.55f) (random.nextFloat() - 0.5f) * 0.3f else 0f
            val x = cos(t) * (0.3 + 0.7 * (across + bend))
            val y = sin(t)
            Vec((x * cos(tilt) - y * sin(tilt)).toFloat(), (x * sin(tilt) + y * cos(tilt)).toFloat(), 0f)
        }
    }
    val dim = Color(0xFFCDC29F)
    val bright = Color(0xFFFFF7DE)
    fun facet(a: Vec, b: Vec, c: Vec, light: Float) =
        Facet(a, b, c, mix(dim, bright, (light + (random.nextFloat() - 0.5f) * 0.4f).coerceIn(0f, 1f)).toArgb())
    (0 until steps).flatMap { i ->
        val low = rows[i]
        val high = rows[i + 1]
        (0..1).flatMap { ring ->
            val light = if (ring == 0) 0.35f else 0.8f
            listOf(
                facet(low[ring], low[ring + 1], high[ring + (i + ring) % 2], light),
                facet(high[ring], low[ring + (i + ring + 1) % 2], high[ring + 1], light)
            )
        }
    }
}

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
                val center = Offset(size.width / 2, size.height / 2)
                val r = 17.dp.toPx()
                val glow = size.minDimension / 2
                if (dayNight.night) {
                    val moon = 19.dp.toPx()
                    // the glow comes from the lit side only, not from the whole disc
                    val lit = center + Offset(moon * 0.55f, -moon * 0.25f)
                    val reach = glow - (lit - center).getDistance()
                    val halo = Brush.radialGradient(listOf(Color(0x55DCE6F5), Color(0x1ADCE6F5), Color.Transparent), lit, reach)
                    val painter = FacetPainter()
                    val facets = Crescent.toMutableList()
                    onDrawBehind {
                        drawCircle(halo, reach, lit)
                        // earthshine: the dark part is barely there
                        drawCircle(Color(0x128FA6D8), moon)
                        drawIntoCanvas { painter.draw(it.nativeCanvas, facets, center, moon) }
                    }
                } else {
                    onDrawBehind {
                        drawCircle(Brush.radialGradient(listOf(Color(0xCCFFF6D0), Color(0x55FFEFB0), Color.Transparent), center, glow), glow)
                        drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFFFE79A)), center, r), r)
                    }
                }
            }
    )
}
