package com.kennzeichen.app.ui.component

import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.data.repository.GermanyMap
import com.kennzeichen.app.data.repository.MapRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The map, or null for the moment in which it is still being loaded. */
@Composable
fun rememberGermanyMap(): GermanyMap? {
    val context = LocalContext.current
    return produceState(GermanyMap.loaded) { value = GermanyMap.load(context) }.value
}

/** Draws into a new bitmap, away from the main thread: a whole map takes a few hundred milliseconds. */
internal suspend fun paintPicture(density: Density, width: Int, height: Int, draw: DrawScope.() -> Unit): ImageBitmap =
    withContext(Dispatchers.Default) {
        ImageBitmap(width, height).also {
            CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(it), Size(width.toFloat(), height.toFloat()), draw)
        }
    }

private data class MapPictureKey(val key: Any, val width: Int, val height: Int)

private val mapPictures = LruCache<MapPictureKey, ImageBitmap>(4)

/** A picture that is drawn in the background and shown when it is ready. [key] stands for all that is visible in it. */
@Composable
internal fun MapPicture(key: Any, modifier: Modifier, draw: DrawScope.() -> Unit) {
    BoxWithConstraints(modifier) {
        val id = MapPictureKey(key, constraints.maxWidth.coerceAtLeast(1), constraints.maxHeight.coerceAtLeast(1))
        val density = LocalDensity.current
        var picture by remember { mutableStateOf(mapPictures[id]) }
        LaunchedEffect(id) {
            picture = mapPictures[id] ?: paintPicture(density, id.width, id.height, draw).also { mapPictures.put(id, it) }
        }
        Canvas(Modifier.fillMaxSize()) { picture?.let { drawImage(it) } }
    }
}

/** Shadow and light side of a region. [natural] is how much of the green landscape shows. */
internal class MapTone(val shade: Color, val lit: Color, val natural: Float = 0f)

/** Colors of the borders between districts and between states. */
internal class MapLines(val district: Color, val state: Color, val districtWidth: Float = 0.6f)

/** Green of the landscape; mountains are only darker. */
private fun nature(z: Float, light: Float, night: Boolean): Color {
    fun color(day: Long, dark: Long) = Color(if (night) dark else day)
    val low = mix(color(0xFF6E8A3C, 0xFF1E3328), color(0xFFBCC766, 0xFF416150), light)
    val high = mix(color(0xFF56702A, 0xFF1C3020), color(0xFF8FA646, 0xFF3A5A3C), light)
    val green = mix(low, high, (z / 16f).coerceIn(0f, 1f))
    return if (night) mix(green, Color(0xFF86B070), 0.42f) else green
}

internal fun MapTone.at(z: Float, light: Float, night: Boolean): Color {
    val plain = mix(shade, lit, light)
    return if (natural > 0f) mix(plain, nature(z, light, night), natural) else plain
}

/**
 * Flat map seen from above. Its north-west corner lies at [at], a kilometre is [scale] pixels long.
 * Regions outside of the picture are skipped.
 */
internal fun DrawScope.drawMap(
    map: GermanyMap, regions: List<MapRegion>, at: Offset, scale: Float, night: Boolean,
    lines: MapLines, shadow: Boolean = true, tone: (MapRegion) -> MapTone
) {
    // on a small map the full relief would only look like grain
    val small = scale < 0.4.dp.toPx()
    val relief = if (small) 0.35f else 1.1f
    val noise = if (small) 0.16f else 0.26f
    fun point(i: Int) = Offset(at.x + map.x[i] * scale, at.y + map.y[i] * scale)

    val chosen = BooleanArray(map.regions.size)
    regions.forEach { chosen[it.index] = true }
    val margin = 12.dp.toPx()
    val visible = regions.filter {
        at.x + it.bounds.right * scale > -margin && at.x + it.bounds.left * scale < size.width + margin &&
            at.y + it.bounds.bottom * scale > -margin && at.y + it.bounds.top * scale < size.height + margin
    }

    val facets = ArrayList<Facet>()
    val dark = ArrayList<Facet>()
    visible.forEach { region ->
        val colors = tone(region)
        // the same grain for a region at every zoom
        val random = Random(region.index)
        val t = region.triangles
        for (k in t.indices step 3) {
            val i = t[k]
            val j = t[k + 1]
            val l = t[k + 2]
            fun corner(n: Int) = Vec(map.x[n], -map.y[n], map.z[n] * relief)
            var normal = (corner(j) - corner(i)).cross(corner(l) - corner(i)).unit()
            if (normal.z < 0f) normal = normal * -1f
            val light = (normal.dot(Sun) * 1.3f - 0.14f + (random.nextFloat() - 0.5f) * noise).coerceIn(0f, 1f)
            val color = colors.at((map.z[i] + map.z[j] + map.z[l]) / 3f, light, night)
            val a = point(i).let { Vec(it.x, -it.y, 0f) }
            val b = point(j).let { Vec(it.x, -it.y, 0f) }
            val c = point(l).let { Vec(it.x, -it.y, 0f) }
            facets += Facet(a, b, c, color.toArgb())
            if (shadow) dark += Facet(a, b, c, android.graphics.Color.BLACK)
        }
    }
    drawIntoCanvas { canvas ->
        val painter = FacetPainter()
        // the map lies on the page like cut cardboard
        if (shadow) for (step in 3 downTo 1) {
            canvas.nativeCanvas.saveLayerAlpha(null, if (night) 60 else 34)
            painter.draw(canvas.nativeCanvas, dark, Offset(-0.7f * step.dp.toPx(), 1.5f * step.dp.toPx()), 1f)
            canvas.nativeCanvas.restore()
        }
        painter.draw(canvas.nativeCanvas, facets, Offset.Zero, 1f)
    }

    val districts = Path()
    val states = Path()
    map.edges.forEach { edge ->
        val left = chosen[edge.left]
        val right = edge.right >= 0 && chosen[edge.right]
        if (!left && !right) return@forEach
        val inside = left && right && map.regions[edge.left].bundesland == map.regions[edge.right].bundesland
        val a = point(edge.a)
        val b = point(edge.b)
        (if (inside) districts else states).apply { moveTo(a.x, a.y); lineTo(b.x, b.y) }
    }
    if (lines.district.alpha > 0f) drawPath(districts, lines.district, style = round(lines.districtWidth.dp.toPx()))
    drawPath(states, lines.state, style = round(1.5.dp.toPx()))
}

private fun round(width: Float) = Stroke(width, join = StrokeJoin.Round, cap = StrokeCap.Round)

/** Outline around some regions together. */
internal fun DrawScope.outlineRegions(map: GermanyMap, regions: List<MapRegion>, at: Offset, scale: Float, color: Color, width: Float) {
    val chosen = regions.map { it.index }.toSet()
    val path = Path()
    map.edges.forEach { edge ->
        if ((edge.left in chosen) != (edge.right in chosen)) {
            path.moveTo(at.x + map.x[edge.a] * scale, at.y + map.y[edge.a] * scale)
            path.lineTo(at.x + map.x[edge.b] * scale, at.y + map.y[edge.b] * scale)
        }
    }
    drawPath(path, color, style = round(width))
}

/** Low poly pin; its tip is at [tip], the head has the radius [r]. */
internal fun DrawScope.mapPin(tip: Offset, r: Float, night: Boolean) {
    val dark = Color(if (night) 0xFF7A140E else 0xFF8E130B)
    val bright = Color(if (night) 0xFFD9443A else 0xFFF0483A)
    drawOval(Color.Black.copy(alpha = 0.3f), Offset(tip.x - r * 0.7f, tip.y - r * 0.18f), Size(r * 1.4f, r * 0.4f))
    val head = Offset(tip.x, tip.y - r * 2.3f)
    val steps = 10
    val ring = List(steps) {
        val angle = it * 2 * PI.toFloat() / steps + 0.31f
        Offset(cos(angle), sin(angle))
    }
    val facets = ArrayList<Facet>()
    fun add(a: Offset, b: Offset, c: Offset, light: Float) {
        facets += Facet(Vec(a.x, -a.y, 0f), Vec(b.x, -b.y, 0f), Vec(c.x, -c.y, 0f), mix(dark, bright, light.coerceIn(0f, 1f)).toArgb())
    }
    for (i in 0 until steps) {
        val a = ring[i]
        val b = ring[(i + 1) % steps]
        val between = (a + b) / 2f
        val light = 0.5f + 0.35f * between.x - 0.4f * between.y + (i % 2) * 0.1f
        if (between.y > 0.1f) add(head + a * r, head + b * r, tip, light)
        add(head + a * r, head + b * r, head + a * r * 0.55f, light)
        add(head + b * r, head + b * r * 0.55f, head + a * r * 0.55f, light + 0.1f)
    }
    drawIntoCanvas { FacetPainter().draw(it.nativeCanvas, facets, Offset.Zero, 1f) }
    drawCircle(Color(if (night) 0xFFD9D5C8 else 0xFFFFFFFF), r * 0.56f, head)
}
