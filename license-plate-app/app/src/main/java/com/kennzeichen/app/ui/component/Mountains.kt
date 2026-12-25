package com.kennzeichen.app.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

/*
 * Low poly mountains: two ranges of triangulated terrain. From every summit a spur runs towards the viewer,
 * so that one flank of it catches the sun and the other one lies in the shade.
 */

/** A summit at [x] (part of the width), [height] above the horizon (part of the screen height). */
private class Peak(val x: Float, val height: Float, val halfWidth: Float, val slant: Float)

private class Rock(val shade: Color, val lit: Color, val foot: Color, val snowShade: Color, val snowLit: Color)

private val FarPeaks = listOf(
    Peak(0.04f, 0.084f, 0.24f, 0.03f), Peak(0.23f, 0.122f, 0.3f, -0.05f), Peak(0.47f, 0.083f, 0.22f, 0.04f),
    Peak(0.71f, 0.132f, 0.32f, 0.05f), Peak(0.96f, 0.098f, 0.24f, -0.03f)
)
private val NearPeaks = listOf(
    Peak(-0.03f, 0.084f, 0.27f, 0.04f), Peak(0.38f, 0.069f, 0.24f, -0.04f), Peak(0.56f, 0.056f, 0.18f, 0.03f),
    Peak(0.9f, 0.087f, 0.29f, -0.06f)
)

/** How far down a row of corners is, from the crest to the foot. */
private val Rows = floatArrayOf(0f, 0.2f, 0.45f, 0.72f, 1f)

private fun DrawScope.range(
    painter: FacetPainter, horizon: Float, peaks: List<Peak>, columns: Int, rock: Rock, snowLine: Float, random: Random
) {
    val wide = size.width / size.height
    // evenly spread with some disorder; the closest one is moved onto each summit, so that it stays sharp
    val xs = FloatArray(columns + 1) { (it + (random.nextFloat() - 0.5f) * 0.6f) / columns * 1.1f - 0.05f }
    peaks.forEach { peak -> xs[xs.indices.minBy { abs(xs[it] - peak.x) }] = peak.x }
    xs.sort()

    fun tent(x: Float, center: Float, half: Float) = (1f - abs(x - center) / half).coerceAtLeast(0f)

    val crest = FloatArray(xs.size) { i ->
        val summit = peaks.maxOf { it.height * tent(xs[i], it.x, it.halfWidth).pow(0.8f) }
        val isSummit = peaks.any { it.x == xs[i] }
        maxOf(summit, 0.035f) * (if (isSummit) 1f else 0.9f + random.nextFloat() * 0.16f)
    }
    val corners = Rows.mapIndexed { row, t ->
        List(xs.size) { i ->
            val inner = row > 0 && row < Rows.lastIndex
            val x = xs[i] + if (inner) (random.nextFloat() - 0.5f) * 0.45f / columns else 0f
            val y = when (row) {
                0 -> crest[i]
                Rows.lastIndex -> -0.006f
                else -> crest[i] * (1f - t) * (0.86f + random.nextFloat() * 0.28f)
            }
            // the spurs stick out towards the viewer
            val spur = peaks.maxOf { it.height * tent(x, it.x + it.slant * t * 2f, it.halfWidth * 0.55f) }
            val z = t * 0.07f + spur * 0.85f * (0.4f + 0.6f * t) + (random.nextFloat() - 0.5f) * 0.022f
            Vec(x * wide, y, z)
        }
    }

    val highest = peaks.maxOf { it.height }
    val facets = ArrayList<Facet>()
    fun face(a: Vec, b: Vec, c: Vec) {
        var normal = (b - a).cross(c - a).unit()
        if (normal.z < 0f) normal = normal * -1f
        val light = (normal.dot(Sun) * 1.3f - 0.22f + (random.nextFloat() - 0.5f) * 0.12f).coerceIn(0f, 1f)
        val height = (a.y + b.y + c.y) / 3f
        val color = if (height > snowLine) mix(rock.snowShade, rock.snowLit, light)
        // the haze gets thicker towards the foot
        else mix(mix(rock.shade, rock.lit, light), rock.foot, (1f - height / highest * 1.5f).coerceIn(0f, 0.8f))
        facets += Facet(a, b, c, color.toArgb())
    }
    for (row in 0 until Rows.lastIndex) for (i in 0 until xs.size - 1) {
        val a = corners[row][i]; val b = corners[row][i + 1]
        val c = corners[row + 1][i]; val d = corners[row + 1][i + 1]
        // cut along changing diagonals, so that no pattern shows
        if (random.nextBoolean()) {
            face(a, b, c); face(b, d, c)
        } else {
            face(a, b, d); face(a, d, c)
        }
    }
    drawIntoCanvas { painter.draw(it.nativeCanvas, facets, Offset(0f, horizon), size.height) }
}

/** A pale far range with a little snow and a lower, stronger one in front of it. */
internal fun DrawScope.mountains(horizon: Float, night: Boolean) {
    // own random numbers: changing the mountains does not change anything else
    val random = Random(7)
    val painter = FacetPainter()
    val far = if (night) Rock(Color(0xFF162335), Color(0xFF25374F), Color(0xFF223246), Color(0xFF27384F), Color(0xFF39506B))
    else Rock(Color(0xFF7896AE), Color(0xFFC4D4D3), Color(0xFFB4C8CC), Color(0xFFC3D5E0), Color(0xFFF4F4EE))
    val near = if (night) Rock(Color(0xFF101A28), Color(0xFF1C2B3C), Color(0xFF1B2838), Color.Black, Color.Black)
    else Rock(Color(0xFF537482), Color(0xFFA3BBAF), Color(0xFF9DB4B4), Color.Black, Color.Black)
    range(painter, horizon, FarPeaks, 26, far, 0.092f, random)
    range(painter, horizon, NearPeaks, 23, near, 1f, random)
}
