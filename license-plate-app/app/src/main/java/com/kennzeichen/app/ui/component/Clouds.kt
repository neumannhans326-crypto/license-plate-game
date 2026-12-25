package com.kennzeichen.app.ui.component

import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.delay

/*
 * Low poly clouds: every cloud is one closed 3D model with soft bulges, lit by the sun in the upper right.
 * It is calculated and drawn once into a small bitmap; while it drifts, only that bitmap is moved.
 */

/**
 * One bulge of a cloud. The balls only give the cloud its form and are never drawn themselves. The cloud
 * reaches from x = -1 to 1, its flat underside is at y = 0, z points to the viewer.
 */
private class Puff(x: Float, y: Float, val r: Float, z: Float = 0f) {
    val center = Vec(x, y, z)
}

private enum class CloudShape { TOWER, LONG, SMALL }

private fun puffs(shape: CloudShape) = when (shape) {
    CloudShape.TOWER -> listOf(
        Puff(-0.16f, 0.42f, 0.38f), Puff(0.33f, 0.3f, 0.32f, 0.04f), Puff(-0.56f, 0.2f, 0.28f, 0.04f), Puff(0.67f, 0.13f, 0.23f),
        Puff(-0.8f, 0.1f, 0.19f), Puff(0.84f, 0.09f, 0.15f), Puff(0.02f, 0.1f, 0.34f, 0.12f),
        Puff(-0.33f, 0.09f, 0.22f, 0.26f), Puff(0.16f, 0.1f, 0.22f, 0.32f), Puff(0.5f, 0.05f, 0.18f, 0.22f)
    )
    CloudShape.LONG -> listOf(
        Puff(0.14f, 0.3f, 0.32f), Puff(-0.3f, 0.21f, 0.27f, 0.03f), Puff(0.54f, 0.17f, 0.24f, 0.03f), Puff(-0.62f, 0.12f, 0.21f),
        Puff(0.8f, 0.09f, 0.17f), Puff(-0.83f, 0.07f, 0.15f), Puff(0f, 0.08f, 0.28f, 0.08f),
        Puff(-0.42f, 0.05f, 0.17f, 0.22f), Puff(0.02f, 0.07f, 0.2f, 0.27f), Puff(0.42f, 0.06f, 0.17f, 0.24f)
    )
    CloudShape.SMALL -> listOf(
        Puff(-0.14f, 0.36f, 0.4f), Puff(0.4f, 0.24f, 0.33f, 0.05f), Puff(-0.6f, 0.16f, 0.27f, 0.04f), Puff(0.76f, 0.11f, 0.21f),
        Puff(0.05f, 0.1f, 0.34f, 0.12f)
    )
}

/** How far [p] is outside of the balls, negative inside. Where two balls meet, the valley is rounded. */
private fun List<Puff>.distance(p: Vec): Float {
    var nearest = 10f
    for (i in indices) {
        val c = this[i].center
        val x = p.x - c.x; val y = p.y - c.y; val z = p.z - c.z
        val d = sqrt(x * x + y * y + z * z) - this[i].r
        val blend = (ROUNDING - abs(nearest - d)).coerceAtLeast(0f) / ROUNDING
        nearest = minOf(nearest, d) - blend * blend * ROUNDING / 4f
    }
    return nearest
}

private const val ROUNDING = 0.06f

/** The outermost point of the cloud seen from [from] in the direction [way]. */
private fun List<Puff>.surface(from: Vec, way: Vec): Vec {
    // walk from outside inwards until the cloud is hit: the distance to the balls is always a safe step
    var inside = 1.6f
    var outside = inside
    while (inside > 0f) {
        val away = distance(from + way * inside)
        if (away <= 0f) break
        outside = inside
        inside -= maxOf(away, 0.02f)
    }
    // then halve the last step a few times
    repeat(6) {
        val middle = (inside + outside) / 2f
        if (distance(from + way * middle) > 0f) outside = middle else inside = middle
    }
    return from + way * inside
}

private val FineBall by lazy { Ball(6) }
private val CoarseBall by lazy { Ball(4) }

/** Colors of the clouds, from the underside to the side that is lit by the sun or the moon. */
private class Lighting(val shade: Color, val middle: Color, val lit: Color)

private val DayLight = Lighting(Color(0xFF9FB1C0), Color(0xFFDCDBDB), Color(0xFFFFFBF4))
private val MoonLight = Lighting(Color(0xFF1B2738), Color(0xFF34455B), Color(0xFF66798F))

/** Draws a cloud whose underside is centered at [base]. [haze] from 0 to 1 lets it fade into the [sky]. */
private fun DrawScope.cloud(base: Offset, width: Float, shape: CloudShape, seed: Int, haze: Float, sky: Color, colors: Lighting) {
    val random = Random(seed)
    val puffs = puffs(shape)
    val mesh = if (shape == CloudShape.SMALL) CoarseBall else FineBall
    // pull every corner of the ball out to the surface of the cloud
    val turn = random.nextFloat() * 6.28f
    val tilt = random.nextFloat() * 6.28f
    val turnCos = cos(turn); val turnSin = sin(turn)
    val tiltCos = cos(tilt); val tiltSin = sin(tilt)
    val inner = Vec(0f, 0.12f, 0f)
    val points = mesh.corners.map { p ->
        // turn the ball differently for every cloud, dent it a little and cut it off at the underside
        val x = p.x * turnCos - p.z * turnSin
        val z = p.x * turnSin + p.z * turnCos
        val y = p.y * tiltCos - z * tiltSin
        val way = Vec(x, y * 0.7f, (p.y * tiltSin + z * tiltCos) * 0.7f).unit()
        val v = inner + (puffs.surface(inner, way) - inner) * (0.975f + random.nextFloat() * 0.05f)
        val floor = -0.05f - random.nextFloat() * 0.035f
        if (v.y < floor) Vec(v.x, floor, v.z) else v
    }
    val facets = ArrayList<Facet>()
    mesh.faces.forEach { (i, j, k) ->
        val a = points[i]; val b = points[j]; val c = points[k]
        val normal = (b - a).cross(c - a).unit()
        if (normal.z > 0f) {
            // light of the sun, a little sky light from above and darkness towards the underside
            val height = (a.y + b.y + c.y) / 3f
            val light = 0.08f + 0.8f * normal.dot(Sun).coerceAtLeast(0f) + 0.2f * normal.y +
                0.28f * (height / 0.6f).coerceIn(0f, 1f) + (random.nextFloat() - 0.5f) * 0.1f
            val color = if (light < 0.55f) mix(colors.shade, colors.middle, (light / 0.55f).coerceIn(0f, 1f))
            else mix(colors.middle, colors.lit, ((light - 0.55f) / 0.62f).coerceIn(0f, 1f))
            facets += Facet(a, b, c, mix(color, sky, haze).toArgb())
        }
    }
    drawIntoCanvas { FacetPainter().draw(it.nativeCanvas, facets, base, width / 2f) }
}

/**
 * One cloud of the sky. [start] is its center at the beginning and [y] its underside, both as a part of the
 * sky's size. Distant clouds are smaller, paler and slower. All stay above the hills.
 */
private class Drifter(
    val start: Float, val y: Float, val width: Float, val shape: CloudShape, val seed: Int, val haze: Float, val dpPerSecond: Float
)

// from back to front
private val Drifters = listOf(
    Drifter(0.47f, 0.695f, 0.16f, CloudShape.SMALL, 6, 0.32f, 2.4f),
    Drifter(0.12f, 0.685f, 0.34f, CloudShape.TOWER, 12, 0.22f, 3f),
    Drifter(0.6f, 0.05f, 0.17f, CloudShape.SMALL, 8, 0.12f, 3.6f),
    Drifter(0.76f, 0.645f, 0.5f, CloudShape.LONG, 5, 0.12f, 4.2f),
    Drifter(0.23f, 0.094f, 0.42f, CloudShape.TOWER, 3, 0f, 5f)
)

// by night only a few small ones, so that the stars stay visible
private val NightDrifters = listOf(
    Drifter(0.78f, 0.66f, 0.14f, CloudShape.SMALL, 6, 0.25f, 2.4f),
    Drifter(0.4f, 0.625f, 0.25f, CloudShape.LONG, 5, 0.1f, 3.2f),
    Drifter(0.32f, 0.07f, 0.2f, CloudShape.TOWER, 3, 0f, 4f)
)

private data class CloudKey(val seed: Int, val width: Int, val night: Boolean)

/** Finished clouds, so that changing screens does not calculate them again. */
private val cloudPictures = LruCache<CloudKey, ImageBitmap>(10)

/** The clouds go on from here on every screen. */
private val driftStart = SystemClock.uptimeMillis()

private const val TICK_MS = 33L

/**
 * Clouds that slowly drift from right to left and come in again on the right. They move 20 to 30 times a second,
 * only while the app is visible, and stand still when animations are switched off in the system.
 */
@Composable
internal fun DriftingClouds(night: Boolean, modifier: Modifier = Modifier) {
    var seconds by remember { mutableStateOf((SystemClock.uptimeMillis() - driftStart) / 1000f) }
    LaunchedEffect(Unit) {
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@LaunchedEffect
        while (true) {
            delay(TICK_MS)
            // waits here while the app is in the background
            withFrameNanos { seconds = (SystemClock.uptimeMillis() - driftStart) / 1000f }
        }
    }
    // own layer: moving the clouds does not redraw the landscape or the signs
    Spacer(
        modifier.graphicsLayer().drawWithCache {
            val unit = minOf(size.width, size.height * 0.6f)
            val clouds = (if (night) NightDrifters else Drifters).map { it to cloudPicture(it, unit * it.width, night) }
            onDrawBehind {
                clouds.forEach { (cloud, picture) ->
                    val way = size.width + picture.width
                    val gone = size.width - (cloud.start * size.width - picture.width / 2f) + cloud.dpPerSecond.dp.toPx() * seconds
                    drawImage(picture, Offset(size.width - gone.mod(way), cloud.y * size.height - picture.height * UNDERSIDE))
                }
            }
        }
    )
}

/** Where the underside of a cloud is in its picture. */
private const val UNDERSIDE = 0.9f

private fun CacheDrawScope.cloudPicture(cloud: Drifter, width: Float, night: Boolean): ImageBitmap {
    val key = CloudKey(cloud.seed, width.toInt(), night)
    cloudPictures[key]?.let { return it }
    val picture = ImageBitmap((width * 1.12f).toInt().coerceAtLeast(1), (width * 0.52f).toInt().coerceAtLeast(1))
    val area = Size(picture.width.toFloat(), picture.height.toFloat())
    CanvasDrawScope().draw(this, layoutDirection, Canvas(picture), area) {
        cloud(
            Offset(area.width / 2f, area.height * UNDERSIDE), width, cloud.shape, cloud.seed, cloud.haze,
            (if (night) NightSky else DaySky)[if (cloud.y < 0.4f) 0 else 1], if (night) MoonLight else DayLight
        )
    }
    cloudPictures.put(key, picture)
    return picture
}
