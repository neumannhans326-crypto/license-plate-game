package com.kennzeichen.app.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Low poly ground: a rolling wheat field with crop rows and hay bales, and in front of it a meadow of faceted
 * ground with angular tufts, stones and flowers. Flat shapes are given in pixels, y pointing down.
 */

/** Shades of the meadow, from the shadow between the blades to the sunny side of one. */
private class Greens(night: Boolean) {
    val shadow = Color(if (night) 0xFF070B07 else 0xFF26351A)
    val ground = (if (night) listOf(0xFF111A0F, 0xFF152012, 0xFF121C16, 0xFF192314)
    else listOf(0xFF4E6A30, 0xFF5D7A36, 0xFF486435, 0xFF6B843A)).map { Color(it) }
    val blades = (if (night) listOf(0xFF202E1A, 0xFF273720, 0xFF1F2E24, 0xFF2D3B23)
    else listOf(0xFF668535, 0xFF7C9A40, 0xFF57793B, 0xFF92A84B)).map { Color(it) }
}

private fun MutableList<Facet>.flat(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, color: Color) {
    add(Facet(Vec(ax, -ay, 0f), Vec(bx, -by, 0f), Vec(cx, -cy, 0f), color.toArgb()))
}

private fun DrawScope.paint(painter: FacetPainter, facets: MutableList<Facet>) {
    drawIntoCanvas { painter.draw(it.nativeCanvas, facets, Offset.Zero, 1f) }
    facets.clear()
}

/** A clump of pointed blades folded along the middle: the right half catches the sun, the left one does not. */
private fun MutableList<Facet>.tuft(
    x: Float, y: Float, length: Float, width: Float, blades: Int, tone: Color, greens: Greens, random: Random
) {
    // the outer blades first, so that the upright ones in the middle cover them
    val sides = List(blades) { it / (blades - 1f) * 2f - 1f }.sortedByDescending { kotlin.math.abs(it) }
    for (side in sides) {
        val l = length * (1f - 0.3f * kotlin.math.abs(side) + (random.nextFloat() - 0.5f) * 0.3f)
        val lean = l * (side * 0.46f + (random.nextFloat() - 0.6f) * 0.18f)
        val base = x + side * width * 0.8f
        val bendX = base + lean * 0.3f
        val bendY = y - l * 0.58f
        val color = mix(tone, greens.shadow, random.nextFloat() * 0.14f)
        val dark = mix(color, greens.shadow, 0.42f)
        val half = width * 0.5f
        // pointed at the foot, widest at the bend
        val low = y + half * 0.7f
        flat(base, low, bendX - half, bendY, base - half * 0.6f, y - half * 0.5f, dark)
        flat(base, low, base + lean, y - l, bendX - half, bendY, dark)
        flat(base, low, base + half * 0.6f, y - half * 0.5f, bendX + half, bendY, color)
        flat(base, low, bendX + half, bendY, base + lean, y - l, color)
    }
}

/** A round hay bale lying at [foot], seen a little from its sunny end. */
private fun DrawScope.bale(painter: FacetPainter, foot: Offset, r: Float, night: Boolean, random: Random) {
    val shade = Color(if (night) 0xFF14170F else 0xFF7E6A30)
    val lit = Color(if (night) 0xFF343624 else 0xFFEDD787)
    drawOval(Color.Black.copy(alpha = if (night) 0.3f else 0.2f), Offset(foot.x - r * 2.1f, foot.y - r * 0.3f), Size(r * 3.6f, r * 0.55f))
    val corners = 10
    val turn = 0.6f + random.nextFloat() * 0.3f
    val axis = Vec(cos(turn), 0f, sin(turn))
    val side = Vec(-sin(turn), 0f, cos(turn))
    fun point(end: Float, i: Int, radius: Float): Vec {
        val a = i * 2f * PI.toFloat() / corners + 0.3f
        return axis * end + side * (cos(a) * radius) + Vec(0f, 0.95f + sin(a) * radius, 0f)
    }
    val facets = ArrayList<Facet>()
    fun face(a: Vec, b: Vec, c: Vec, normal: Vec, tint: Float) {
        if (normal.z <= 0f) return
        val light = (0.1f + 0.75f * normal.dot(Sun).coerceAtLeast(0f) + 0.2f * normal.y + tint + random.nextFloat() * 0.08f)
        facets += Facet(a, b, c, mix(shade, lit, light.coerceIn(0f, 1f)).toArgb())
    }
    val middle = axis * 0.85f + Vec(0f, 0.95f, 0f)
    for (i in 0 until corners) {
        val a = (i + 0.5f) * 2f * PI.toFloat() / corners + 0.3f
        val out = side * cos(a) + Vec(0f, sin(a), 0f)
        face(point(-0.85f, i, 1f), point(0.85f, i, 1f), point(0.85f, i + 1, 1f), out, 0f)
        face(point(-0.85f, i, 1f), point(0.85f, i + 1, 1f), point(-0.85f, i + 1, 1f), out, -0.05f)
        // the rolled up end: a brighter rim around a darker core
        face(point(0.85f, i, 1f), point(0.85f, i + 1, 1f), point(0.85f, i, 0.55f), axis, 0.08f)
        face(point(0.85f, i + 1, 1f), point(0.85f, i + 1, 0.55f), point(0.85f, i, 0.55f), axis, 0.08f)
        face(point(0.85f, i, 0.55f), point(0.85f, i + 1, 0.55f), middle, axis, if (i % 2 == 0) -0.22f else -0.12f)
    }
    drawIntoCanvas { painter.draw(it.nativeCanvas, facets, foot, r) }
}

/** The wheat field from the [horizon] down to below the meadow, with crop rows towards a vanishing point. */
internal fun DrawScope.field(horizon: Float, night: Boolean) {
    // own random numbers: changing the field does not change anything else
    val random = Random(11)
    val painter = FacetPainter()
    val w = size.width
    val h = size.height
    val shade = Color(if (night) 0xFF121810 else 0xFFA08F48)
    val lit = Color(if (night) 0xFF222A1B else 0xFFD6C67A)
    val far = Color(if (night) 0xFF1B251F else 0xFFC3BD8C)
    drawRect(mix(shade, lit, 0.5f), Offset(0f, horizon), Size(w, h * 0.09f))

    val vanishX = w * 0.58f
    val vanishY = horizon - h * 0.035f
    val step = 0.2f
    val first = -vanishX / (horizon - vanishY) - step
    val columns = ((w / (horizon - vanishY)) / step).toInt() + 3
    val rows = 8
    val points = List(rows + 1) { row ->
        val t = row / rows.toFloat()
        val y = horizon + h * 0.09f * t * (0.35f + 0.65f * t)
        val cell = step * (y - vanishY)
        List(columns + 1) { column ->
            val x = vanishX + (first + column * step) * (y - vanishY) + (random.nextFloat() - 0.5f) * cell * 0.45f
            val lift = if (row == 0) 0f else (random.nextFloat() - 0.5f) * h * 0.09f / rows * 0.5f
            Offset(x, y + lift)
        }
    }
    val facets = ArrayList<Facet>()
    fun face(a: Offset, b: Offset, c: Offset, row: Int, tone: Float) {
        if (maxOf(a.x, b.x, c.x) < 0f || minOf(a.x, b.x, c.x) > w) return
        val x = (a.x + b.x + c.x) / 3f / w
        // gentle hills: broad bands of light and shade
        val roll = 0.17f * sin(x * 8f + row * 0.55f) + 0.1f * sin(x * 19f - row * 0.9f)
        val color = mix(shade, lit, (tone + roll + (random.nextFloat() - 0.5f) * 0.22f).coerceIn(0f, 1f))
        val distance = (1f - (row + 0.5f) / rows * 2.2f).coerceAtLeast(0f)
        facets.flat(a.x, a.y, b.x, b.y, c.x, c.y, mix(color, far, distance * 0.8f))
    }
    for (row in 0 until rows) for (column in 0 until columns) {
        val a = points[row][column]; val b = points[row][column + 1]
        val c = points[row + 1][column]; val d = points[row + 1][column + 1]
        val tone = if (column % 2 == 0) 0.66f else 0.36f
        if (random.nextBoolean()) {
            face(a, b, c, row, tone + 0.07f); face(b, d, c, row, tone - 0.07f)
        } else {
            face(a, b, d, row, tone + 0.07f); face(a, d, c, row, tone - 0.07f)
        }
    }
    paint(painter, facets)

    // x as a part of the width, depth below the horizon and radius as parts of the height; clear of the posts
    bale(painter, Offset(w * 0.47f, horizon + h * 0.029f), h * 0.0072f, night, random)
    bale(painter, Offset(w * 0.93f, horizon + h * 0.031f), h * 0.0068f, night, random)
    bale(painter, Offset(w * 0.37f, horizon + h * 0.052f), h * 0.0112f, night, random)
    bale(painter, Offset(w * 0.66f, horizon + h * 0.058f), h * 0.0122f, night, random)
}

/** A small stone: three sides of a flat, crooked pyramid. */
private fun MutableList<Facet>.stone(x: Float, y: Float, r: Float, night: Boolean, random: Random) {
    val light = Color(if (night) 0xFF343B40 else 0xFFB9BCB0)
    val dark = Color(if (night) 0xFF151A1C else 0xFF5F675C)
    val topX = x + r * (random.nextFloat() - 0.3f) * 0.5f
    val topY = y - r * (0.7f + random.nextFloat() * 0.2f)
    val left = x - r; val right = x + r
    val low = y + r * 0.2f
    flat(left, y - r * 0.1f, topX, topY, x - r * 0.25f, low, mix(dark, light, 0.35f))
    flat(x - r * 0.25f, low, topX, topY, x + r * 0.45f, low, mix(dark, light, 0.6f))
    flat(x + r * 0.45f, low, topX, topY, right, y - r * 0.15f, light)
    flat(left, y - r * 0.1f, x - r * 0.25f, low, x - r * 0.7f, low - r * 0.05f, dark)
}

/** A flower head of five pointed petals on a short stalk. */
private fun MutableList<Facet>.flower(x: Float, y: Float, r: Float, petal: Color, center: Color, stalk: Color) {
    flat(x - r * 0.18f, y + r * 2.4f, x + r * 0.18f, y + r * 2.4f, x, y, stalk)
    for (i in 0 until 5) {
        val a = i * 1.2566f - 1.5708f
        fun px(angle: Float, radius: Float) = x + cos(angle) * radius
        fun py(angle: Float, radius: Float) = y + sin(angle) * radius * 0.72f
        val color = mix(petal, stalk, if (cos(a) < -0.1f) 0.22f else 0f)
        flat(x, y, px(a - 0.55f, r * 0.75f), py(a - 0.55f, r * 0.75f), px(a, r * 1.15f), py(a, r * 1.15f), color)
        flat(x, y, px(a, r * 1.15f), py(a, r * 1.15f), px(a + 0.55f, r * 0.75f), py(a + 0.55f, r * 0.75f), mix(color, stalk, 0.1f))
    }
    for (i in 0 until 5) {
        val a = i * 1.2566f
        val b = a + 1.2566f
        flat(x, y - r * 0.12f, x + cos(a) * r * 0.36f, y + sin(a) * r * 0.27f, x + cos(b) * r * 0.36f, y + sin(b) * r * 0.27f, center)
    }
}

/** The meadow at the bottom of the screen. Its upper edge at about [top] is uneven. */
internal fun DrawScope.meadow(top: Float, night: Boolean) {
    val random = Random(5)
    val painter = FacetPainter()
    val greens = Greens(night)
    val w = size.width
    val depth = size.height - top
    val unit = 1.dp.toPx()

    // faceted ground, cells growing towards the viewer
    val vanishY = top - depth * 0.3f
    val step = 0.3f
    val first = -w / 2f / (top - vanishY) - step * 2f
    val columns = ((w / (top - vanishY)) / step).toInt() + 5
    val rows = 9
    val points = List(rows + 1) { row ->
        val t = row / rows.toFloat()
        val y = top + depth * 1.04f * t * (0.35f + 0.65f * t)
        val cell = step * (y - vanishY)
        List(columns + 1) { column ->
            val x = w / 2f + (first + column * step) * (y - vanishY) + (random.nextFloat() - 0.5f) * cell * 0.8f
            val wave = if (row == 0) sin(x / w * 11f) * 0.026f + sin(x / w * 29f) * 0.012f + (random.nextFloat() - 0.5f) * 0.04f
            else (random.nextFloat() - 0.5f) * 0.035f * (1f + t)
            Offset(x, y + wave * depth)
        }
    }
    val facets = ArrayList<Facet>()
    fun face(a: Offset, b: Offset, c: Offset, t: Float) {
        if (maxOf(a.x, b.x, c.x) < 0f || minOf(a.x, b.x, c.x) > w) return
        var tone = greens.ground.random(random)
        val slope = random.nextFloat() - 0.5f
        tone = if (slope > 0f) mix(tone, greens.blades[3], slope * 0.7f) else mix(tone, greens.shadow, -slope * 0.6f)
        val color = mix(tone, greens.shadow, (t - 0.25f).coerceAtLeast(0f) * 0.5f)
        facets.flat(a.x, a.y, b.x, b.y, c.x, c.y, color)
    }
    for (row in 0 until rows) for (column in 0 until columns) {
        val a = points[row][column]; val b = points[row][column + 1]
        val c = points[row + 1][column]; val d = points[row + 1][column + 1]
        val t = row / rows.toFloat()
        if (random.nextBoolean()) {
            face(a, b, c, t); face(b, d, c, t)
        } else {
            face(a, b, d, t); face(a, d, c, t)
        }
    }
    paint(painter, facets)

    // tufts from back to front, with stones and flowers in between
    var y = top + unit
    while (y < size.height + 20f * unit) {
        val near = ((y - top) / depth).coerceIn(0f, 1f)
        val gap = (13f + 31f * near) * unit
        var x = -random.nextFloat() * gap
        while (x < w + gap * 0.5f) {
            val footX = x + (random.nextFloat() - 0.5f) * gap * 0.3f
            val footY = y + (random.nextFloat() - 0.5f) * gap * 0.6f
            val length = (9f + 25f * near) * unit * (0.65f + random.nextFloat() * 0.7f)
            val width = (2.2f + 3.9f * near) * unit
            // patches of the same green, so that it does not flicker
            val patch = sin(footX / w * 9f + footY / depth * 7f) + sin(footX / w * 4f - footY / depth * 13f)
            val index = (((patch + 2f) / 4f + (random.nextFloat() - 0.5f) * 0.3f) * greens.blades.size).toInt()
                .coerceIn(0, greens.blades.size - 1)
            val tone = mix(greens.blades[index], greens.shadow, (near - 0.35f).coerceAtLeast(0f) * 0.45f)
            val kind = random.nextFloat()
            if (kind < 0.014f && near > 0.06f) {
                facets.stone(footX, footY, (5f + 15f * near) * unit, night, random)
            } else {
                drawOval(
                    greens.shadow.copy(alpha = 0.3f), Offset(footX - width * 2.2f, footY - width * 0.4f), Size(width * 4f, width * 1.3f)
                )
                facets.tuft(footX, footY, length, width, 5 + random.nextInt(4), tone, greens, random)
                if (kind > 0.93f) {
                    val white = random.nextFloat() < 0.6f
                    val petal = Color(if (white) 0xFFF4F1E4 else 0xFFF2C94C)
                    facets.flower(
                        footX + width, footY - length * 0.62f, (2.2f + 4f * near) * unit,
                        if (night) mix(petal, greens.shadow, 0.78f) else petal,
                        if (night) Color(0xFF3A3218) else Color(if (white) 0xFFE9B63A else 0xFFC98A2E),
                        greens.blades[0]
                    )
                }
            }
            paint(painter, facets)
            x += gap * (0.75f + random.nextFloat() * 0.55f)
        }
        y += gap * 0.4f
    }
}

/** Trodden earth around the foot of a post: a flat, many cornered patch. */
internal fun DrawScope.postEarth(center: Offset, radius: Float, night: Boolean) {
    val random = Random(9)
    val greens = Greens(night)
    val earth = Color(if (night) 0xFF0E0F0A else 0xFF4A4426)
    val facets = ArrayList<Facet>()
    for ((scale, color) in listOf(1f to mix(greens.shadow, greens.ground[0], 0.3f), 0.62f to mix(earth, greens.shadow, 0.4f))) {
        val corners = 11
        val edge = List(corners) {
            val a = it * 2f * PI.toFloat() / corners
            val r = radius * scale * (0.8f + random.nextFloat() * 0.3f)
            Offset(center.x + cos(a) * r, center.y + sin(a) * r * 0.24f)
        }
        for (i in 0 until corners) {
            val a = edge[i]; val b = edge[(i + 1) % corners]
            facets.flat(center.x, center.y, a.x, a.y, b.x, b.y, mix(color, earth, random.nextFloat() * 0.35f))
        }
    }
    paint(FacetPainter(), facets)
}

/** Tufts in front of the foot of a post, filling the small picture of the size of this scope. */
internal fun DrawScope.postTufts(night: Boolean) {
    val random = Random(13)
    val greens = Greens(night)
    val facets = ArrayList<Facet>()
    val ground = size.height * 0.84f
    // from back to front, lower in the middle so that the post stays visible
    listOf(
        -0.27f to -0.03f, 0.25f to -0.02f, -0.36f to 0.05f, -0.1f to 0.05f, 0.34f to 0.06f,
        0.11f to 0.09f, -0.23f to 0.11f, 0.23f to 0.13f, -0.05f to 0.13f, 0.05f to 0.14f
    ).forEach { (x, y) ->
        val length = (19f + random.nextFloat() * 7f).dp.toPx()
        val tone = mix(greens.blades[random.nextInt(greens.blades.size)], greens.shadow, 0.12f)
        facets.tuft(size.width * (0.5f + x), ground + size.height * y, length, 3.dp.toPx(), 6, tone, greens, random)
    }
    paint(FacetPainter(), facets)
}
