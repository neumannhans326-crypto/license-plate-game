package com.kennzeichen.app.ui.component

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import kotlin.math.roundToInt
import kotlin.math.sqrt

/* Shared by the low poly clouds, trees and mountains: 3D models made of flat triangles, lit from the upper right. */

internal class Vec(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(f: Float) = Vec(x * f, y * f, z * f)
    fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun unit() = this * (1f / sqrt(dot(this)).coerceAtLeast(1e-6f))
}

/** Ball made of triangles with shared corners: an icosahedron, whose edges are divided into [parts]. */
internal class Ball(parts: Int) {
    val corners = ArrayList<Vec>()
    val faces = ArrayList<IntArray>()

    init {
        val g = 1.618034f
        val base = ArrayList<Vec>()
        for (a in listOf(-1f, 1f)) for (b in listOf(-g, g)) {
            base += Vec(a, b, 0f).unit(); base += Vec(0f, a, b).unit(); base += Vec(b, 0f, a).unit()
        }
        val known = HashMap<Triple<Int, Int, Int>, Int>()
        fun corner(p: Vec) = known.getOrPut(Triple((p.x * 1000).roundToInt(), (p.y * 1000).roundToInt(), (p.z * 1000).roundToInt())) {
            corners += p.unit()
            corners.size - 1
        }
        // the neighbours of a corner are the five nearest ones
        val near = { a: Vec, b: Vec -> a.dot(b) > 0.4f }
        for (i in 0 until 12) for (j in i + 1 until 12) for (k in j + 1 until 12) {
            val a = base[i]
            if (!near(a, base[j]) || !near(base[j], base[k]) || !near(a, base[k])) continue
            val outwards = (base[j] - a).cross(base[k] - a).dot(a) > 0
            val b = if (outwards) base[j] else base[k]
            val c = if (outwards) base[k] else base[j]
            fun at(u: Int, v: Int) = corner(a + (b - a) * (u / parts.toFloat()) + (c - a) * (v / parts.toFloat()))
            for (u in 0 until parts) for (v in 0 until parts - u) {
                faces += intArrayOf(at(u, v), at(u + 1, v), at(u, v + 1))
                if (u + v < parts - 1) faces += intArrayOf(at(u + 1, v), at(u + 1, v + 1), at(u, v + 1))
            }
        }
    }
}

/** One triangle in its final color. */
internal class Facet(val a: Vec, val b: Vec, val c: Vec, val color: Int) {
    val depth = a.z + b.z + c.z
}

/** Direction towards the sun. */
internal val Sun = Vec(0.62f, 0.62f, 0.48f).unit()

/** Draws triangles with one reused paint and path. */
internal class FacetPainter {
    // the thin outline in the same color closes the seams between the triangles
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL_AND_STROKE; strokeWidth = 0.8f; strokeJoin = Paint.Join.ROUND }
    private val path = Path()

    /** Draws the [facets] from back to front. The origin of the model is at [base], one unit is [scale] pixels. */
    fun draw(canvas: Canvas, facets: MutableList<Facet>, base: Offset, scale: Float) {
        facets.sortBy { it.depth }
        facets.forEach { f ->
            path.rewind()
            path.moveTo(base.x + f.a.x * scale, base.y - f.a.y * scale)
            path.lineTo(base.x + f.b.x * scale, base.y - f.b.y * scale)
            path.lineTo(base.x + f.c.x * scale, base.y - f.c.y * scale)
            path.close()
            paint.color = f.color
            canvas.drawPath(path, paint)
        }
    }
}
