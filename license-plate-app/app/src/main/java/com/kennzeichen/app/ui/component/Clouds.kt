package com.kennzeichen.app.ui.component

import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Low poly clouds: small 3D models of dented balls, lit by the sun in the upper right. They are only
 * calculated while the landscape picture is drawn once, and cost nothing after that.
 */

private class Vec(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(f: Float) = Vec(x * f, y * f, z * f)
    fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun unit() = this * (1f / sqrt(dot(this)).coerceAtLeast(1e-6f))
}

/** One ball of a cloud. The cloud reaches from x = -1 to 1, its flat underside is at y = 0, z points to the viewer. */
private class Puff(x: Float, y: Float, val r: Float, z: Float = 0f) {
    val center = Vec(x, y, z)
}

internal enum class CloudShape { TOWER, LONG, SMALL }

private fun puffs(shape: CloudShape) = when (shape) {
    CloudShape.TOWER -> listOf(
        Puff(-0.2f, 0.34f, 0.44f), Puff(0.28f, 0.24f, 0.36f, 0.05f), Puff(-0.56f, 0.14f, 0.27f, 0.12f), Puff(0.62f, 0.1f, 0.24f, 0.1f),
        Puff(0.04f, 0.08f, 0.3f, 0.3f), Puff(-0.32f, 0.08f, 0.22f, 0.36f), Puff(0.36f, 0.05f, 0.2f, 0.34f),
        Puff(-0.82f, 0.05f, 0.15f, 0.1f), Puff(0.85f, 0.04f, 0.13f, 0.12f), Puff(-0.98f, 0.1f, 0.05f, 0.1f)
    )
    CloudShape.LONG -> listOf(
        Puff(0.18f, 0.24f, 0.34f), Puff(-0.24f, 0.18f, 0.29f, 0.05f), Puff(0.54f, 0.12f, 0.24f, 0.06f), Puff(-0.58f, 0.09f, 0.21f, 0.05f),
        Puff(0f, 0.05f, 0.21f, 0.27f), Puff(0.36f, 0.05f, 0.17f, 0.28f), Puff(-0.4f, 0.03f, 0.15f, 0.22f),
        Puff(0.8f, 0.05f, 0.14f, 0.05f), Puff(-0.84f, 0.04f, 0.12f, 0.05f), Puff(0.98f, 0.13f, 0.045f)
    )
    CloudShape.SMALL -> listOf(
        Puff(-0.12f, 0.28f, 0.46f), Puff(0.42f, 0.18f, 0.36f, 0.08f), Puff(-0.6f, 0.13f, 0.28f, 0.08f), Puff(0.12f, 0.06f, 0.28f, 0.34f),
        Puff(0.8f, 0.08f, 0.18f, 0.05f)
    )
}

/** Ball made of triangles: an icosahedron, whose faces are divided into four when [fine]. */
private class Ball(fine: Boolean) {
    val corners = ArrayList<Vec>()
    val faces: List<IntArray>

    init {
        val g = 1.618034f
        for (a in listOf(-1f, 1f)) for (b in listOf(-g, g)) {
            corners += Vec(a, b, 0f).unit(); corners += Vec(0f, a, b).unit(); corners += Vec(b, 0f, a).unit()
        }
        // the neighbours of a corner are the five nearest ones
        val near = { i: Int, k: Int -> corners[i].dot(corners[k]) > 0.4f }
        val coarse = ArrayList<IntArray>()
        for (i in 0 until 12) for (j in i + 1 until 12) for (k in j + 1 until 12) {
            if (near(i, j) && near(j, k) && near(i, k)) {
                val outwards = (corners[j] - corners[i]).cross(corners[k] - corners[i]).dot(corners[i]) > 0
                coarse += if (outwards) intArrayOf(i, j, k) else intArrayOf(i, k, j)
            }
        }
        val middles = HashMap<Int, Int>()
        fun middle(a: Int, b: Int) = middles.getOrPut(minOf(a, b) * 1000 + maxOf(a, b)) {
            corners += (corners[a] + corners[b]).unit()
            corners.size - 1
        }
        fun divide(all: List<IntArray>) = all.flatMap { (a, b, c) ->
            val ab = middle(a, b); val bc = middle(b, c); val ca = middle(c, a)
            listOf(intArrayOf(a, ab, ca), intArrayOf(b, bc, ab), intArrayOf(c, ca, bc), intArrayOf(ab, bc, ca))
        }
        faces = if (fine) divide(coarse) else coarse
    }
}

private class Facet(val a: Vec, val b: Vec, val c: Vec, val color: Int) {
    val depth = a.z + b.z + c.z
}

private val FineBall by lazy { Ball(true) }
private val CoarseBall by lazy { Ball(false) }

private val Sun = Vec(0.62f, 0.62f, 0.48f).unit()
private val Lit = Color(0xFFFFFBF4)
private val Middle = Color(0xFFDCDBDB)
private val Shade = Color(0xFF9FB1C0)

/** Draws a cloud whose underside is centered at [base]. [haze] from 0 to 1 lets it fade into the [sky]. */
internal fun DrawScope.cloud(base: Offset, width: Float, shape: CloudShape, seed: Int, haze: Float, sky: Color) {
    val random = Random(seed)
    val puffs = puffs(shape)
    val facets = ArrayList<Facet>()
    puffs.forEach { puff ->
        val ball = if (puff.r > 0.1f) FineBall else CoarseBall
        val turn = random.nextFloat() * 6.28f
        val tilt = random.nextFloat() * 6.28f
        val turnCos = cos(turn); val turnSin = sin(turn)
        val tiltCos = cos(tilt); val tiltSin = sin(tilt)
        val points = ball.corners.map { p ->
            // turn every ball differently and dent it, then cut it off at the underside of the cloud
            val x = p.x * turnCos - p.z * turnSin
            val z = p.x * turnSin + p.z * turnCos
            val y = p.y * tiltCos - z * tiltSin
            val v = puff.center + Vec(x, y, p.y * tiltSin + z * tiltCos) * (puff.r * (0.88f + random.nextFloat() * 0.22f))
            val floor = -0.05f - random.nextFloat() * 0.035f
            if (v.y < floor) Vec(v.x, floor, v.z) else v
        }
        ball.faces.forEach { (i, j, k) ->
            val a = points[i]; val b = points[j]; val c = points[k]
            val normal = (b - a).cross(c - a).unit()
            val center = (a + b + c) * (1f / 3f)
            val hidden = normal.z <= 0f || puffs.any { it !== puff && (center - it.center).let { d -> d.dot(d) } < it.r * it.r * 0.38f }
            if (!hidden) {
                // light of the sun, a little sky light from above and darkness towards the underside
                val light = 0.2f + 0.72f * normal.dot(Sun).coerceAtLeast(0f) + 0.14f * normal.y +
                    0.28f * (center.y / 0.6f).coerceIn(0f, 1f) + (random.nextFloat() - 0.5f) * 0.1f
                val color = if (light < 0.55f) mix(Shade, Middle, (light / 0.55f).coerceIn(0f, 1f))
                else mix(Middle, Lit, ((light - 0.55f) / 0.62f).coerceIn(0f, 1f))
                facets += Facet(a, b, c, mix(color, sky, haze).toArgb())
            }
        }
    }
    facets.sortBy { it.depth }
    val scale = width / 2f
    // the thin outline in the same color closes the seams between the triangles
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 0.8f; strokeJoin = Paint.Join.ROUND }
    val path = Path()
    drawIntoCanvas { canvas ->
        facets.forEach { f ->
            path.rewind()
            path.moveTo(base.x + f.a.x * scale, base.y - f.a.y * scale)
            path.lineTo(base.x + f.b.x * scale, base.y - f.b.y * scale)
            path.lineTo(base.x + f.c.x * scale, base.y - f.c.y * scale)
            path.close()
            paint.color = f.color
            canvas.nativeCanvas.drawPath(path, paint)
        }
    }
}
