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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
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
    val sides = List(blades) { it / (blades - 1f) * 2f - 1f }.sortedByDescending { abs(it) }
    for (side in sides) {
        val l = length * (1f - 0.3f * abs(side) + (random.nextFloat() - 0.5f) * 0.3f)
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

private val RoundStone by lazy { Ball(2) }
private val RoughStone by lazy { Ball(1) }

private enum class StoneShape { BOULDER, SLAB, BLOCK, PEBBLES }

/** A stone half sunk into the ground at [x], [y]: a round boulder, a flat slab, an edged block or a few pebbles. */
private fun MutableList<Facet>.stone(x: Float, y: Float, r: Float, shape: StoneShape, night: Boolean, random: Random) {
    if (shape == StoneShape.PEBBLES) {
        body(x - r * 0.75f, y - r * 0.12f, r * 0.42f, 1f, 0.75f, RoundStone, 0.12f, 9f, night, random)
        body(x + r * 0.6f, y - r * 0.2f, r * 0.3f, 1.2f, 0.7f, RoughStone, 0.2f, 9f, night, random)
        body(x + r * 0.05f, y + r * 0.12f, r * 0.52f, 1.15f, 0.7f, RoundStone, 0.12f, 9f, night, random)
        return
    }
    when (shape) {
        StoneShape.BOULDER -> body(x, y, r * 0.85f, 1.05f, 0.95f, RoundStone, 0.14f, 9f, night, random)
        StoneShape.SLAB -> body(x, y, r, 1.25f, 0.8f, RoughStone, 0.16f, 0.3f, night, random)
        else -> body(x, y, r * 0.9f, 0.95f, 1.2f, RoughStone, 0.26f, 0.75f, night, random)
    }
}

/**
 * One closed stone: a ball stretched to [wide] and [high], with corners pushed in and out by [rough] and a
 * slanted top cut off at about [cut].
 */
private fun MutableList<Facet>.body(
    x: Float, y: Float, r: Float, wide: Float, high: Float, mesh: Ball, rough: Float, cut: Float, night: Boolean, random: Random
) {
    val light = Color(if (night) 0xFF343B40 else 0xFFC6C7BB)
    val dark = Color(if (night) 0xFF12171A else 0xFF565E58)
    val turn = random.nextFloat() * 6.28f
    val slant = (random.nextFloat() - 0.5f) * 0.5f
    val points = mesh.corners.map { p ->
        val d = 1f + (random.nextFloat() - 0.5f) * 2f * rough
        val px = (p.x * cos(turn) - p.z * sin(turn)) * wide * d
        val pz = (p.x * sin(turn) + p.z * cos(turn)) * wide * d
        Vec(px, (p.y * high * d).coerceIn(-0.22f, maxOf(cut + px * slant, 0.1f)), pz)
    }
    val base = Vec(x, -y, 0f)
    val start = size
    mesh.faces.forEach { (i, j, k) ->
        val a = points[i]; val b = points[j]; val c = points[k]
        val normal = (b - a).cross(c - a).unit()
        // seen a little from above, so that the top shows
        fun tilted(p: Vec) = Vec(p.x, p.y * 0.87f - p.z * 0.5f, p.z * 0.87f + p.y * 0.5f)
        if (tilted(normal).z > 0f) {
            val bright = 0.12f + 0.8f * normal.dot(Sun).coerceAtLeast(0f) + 0.2f * normal.y + (random.nextFloat() - 0.5f) * 0.1f
            add(Facet(base + tilted(a) * r, base + tilted(b) * r, base + tilted(c) * r, mix(dark, light, bright.coerceIn(0f, 1f)).toArgb()))
        }
    }
    // the parts of one stone stay together
    val sorted = subList(start, size).sortedBy { it.depth }.map { f -> Facet(f.a.flat(), f.b.flat(), f.c.flat(), f.color) }
    while (size > start) removeAt(size - 1)
    addAll(sorted)
}

private fun Vec.flat() = Vec(x, y, 0f)

/** Place of a stone: [x] as a part of the width, [near] from 0 at the field to 1 at the lower edge. */
private class Stone(val x: Float, val near: Float, val scale: Float, val shape: StoneShape)

private class Placed(val foot: Offset, val r: Float, val shape: StoneShape)

// from back to front, clear of the posts
private val Stones = listOf(
    Stone(0.63f, 0.15f, 1.1f, StoneShape.BLOCK), Stone(0.36f, 0.24f, 1.1f, StoneShape.PEBBLES),
    Stone(0.94f, 0.33f, 1f, StoneShape.SLAB), Stone(0.08f, 0.42f, 1.15f, StoneShape.BOULDER),
    Stone(0.53f, 0.5f, 1.1f, StoneShape.SLAB), Stone(0.89f, 0.7f, 1f, StoneShape.PEBBLES),
    Stone(0.35f, 0.76f, 0.9f, StoneShape.BLOCK)
)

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

/**
 * Uneven ground of the meadow. Its corners are scattered at random, in some places dense and in others wide apart,
 * so that no rows show. Bumps and hollows are lit by the sun, and some patches are drier or earthy.
 */
private fun DrawScope.ground(painter: FacetPainter, top: Float, greens: Greens, night: Boolean, random: Random) {
    val w = size.width
    val depth = size.height - top
    val vanishY = top - depth * 0.3f
    val near = top - vanishY
    // u, v is the ground seen from above in such a way that equal triangles grow towards the viewer
    val lowest = ln((size.height + depth * 0.12f - vanishY) / near) * GROUND_STRETCH
    fun reach(v: Float) = w / 2f / (near * exp(v / GROUND_STRETCH)) + 0.6f
    fun waves(u: Float, v: Float) = sin(u * 1.7f + v * 1.1f) + sin(u * 0.9f - v * 2.3f + 2f) + 0.6f * sin(u * 3.7f + v * 2.9f + 4f)

    val corners = ArrayList<Offset>()
    var edge = -reach(0f)
    while (edge < reach(0f)) {
        corners += Offset(edge, 0f)
        edge += 0.12f + random.nextFloat() * 0.4f
    }
    repeat(1100) {
        val v = random.nextFloat() * lowest
        val p = Offset((random.nextFloat() * 2f - 1f) * reach(v), v)
        // distance to the neighbours: from small splinters to broad surfaces
        val room = (0.26f + 0.09f * waves(p.x * 1.6f + 5f, v * 1.6f)).coerceIn(0.13f, 0.46f)
        if (v > 0.1f && corners.none { (it - p).getDistanceSquared() < room * room }) corners += p
    }
    val bumps = FloatArray(corners.size) { 0.05f * waves(corners[it].x, corners[it].y) + (random.nextFloat() - 0.5f) * 0.13f }
    val earth = Color(if (night) 0xFF14150D else 0xFF6A5F38)
    val dry = Color(if (night) 0xFF1E2415 else 0xFF8C9448)

    val screen = corners.mapIndexed { i, p ->
        val s = near * exp(p.y / GROUND_STRETCH)
        val wave = if (p.y == 0f) (sin(p.x * 1.3f) * 0.03f + (random.nextFloat() - 0.5f) * 0.05f) * depth else 0f
        Offset(w / 2f + p.x * s, vanishY + s + wave - bumps[i] * s * 0.35f)
    }
    drawRect(greens.ground[0], Offset(0f, top + depth * 0.08f), Size(w, depth))
    val facets = ArrayList<Facet>()
    for ((i, j, k) in triangles(corners)) {
        val a = screen[i]; val b = screen[j]; val c = screen[k]
        if (maxOf(a.x, b.x, c.x) < 0f || minOf(a.x, b.x, c.x) > w) continue
        fun lifted(n: Int) = Vec(corners[n].x, bumps[n], corners[n].y)
        var normal = (lifted(j) - lifted(i)).cross(lifted(k) - lifted(i)).unit()
        if (normal.y < 0f) normal = normal * -1f
        val u = (corners[i].x + corners[j].x + corners[k].x) / 3f
        val v = (corners[i].y + corners[j].y + corners[k].y) / 3f
        val patch = waves(u * 1.3f + 9f, v * 1.3f)
        var tone = greens.ground[((waves(u * 0.8f, v) + 2.6f) / 5.2f * 4f + (random.nextFloat() - 0.5f)).toInt().coerceIn(0, 3)]
        if (patch > 1.15f) tone = mix(tone, dry, 0.45f) else if (patch < -1.45f) tone = mix(tone, earth, 0.6f)
        // level ground has the light Sun.y
        val light = (normal.dot(Sun) - Sun.y) * 2.1f + (random.nextFloat() - 0.5f) * 0.16f
        tone = if (light > 0f) mix(tone, greens.blades[3], light.coerceAtMost(0.6f)) else mix(tone, greens.shadow, (-light).coerceAtMost(0.6f))
        val t = (minOf(a.y, b.y, c.y) - top) / depth
        facets.flat(a.x, a.y, b.x, b.y, c.x, c.y, mix(tone, greens.shadow, (t - 0.25f).coerceAtLeast(0f) * 0.4f))
    }
    paint(painter, facets)
}

private const val GROUND_STRETCH = 1.8f

/** Connects scattered [points] to triangles that are as little pointed as possible (Delaunay, one point after the other). */
private fun triangles(points: List<Offset>): List<IntArray> {
    class Circle(val corners: IntArray, val x: Double, val y: Double, val r2: Double)
    val n = points.size
    // three helpers far outside, removed at the end
    val xs = DoubleArray(n + 3) { if (it < n) points[it].x.toDouble() else doubleArrayOf(-4000.0, 4000.0, 0.0)[it - n] }
    val ys = DoubleArray(n + 3) { if (it < n) points[it].y.toDouble() else doubleArrayOf(-3000.0, -3000.0, 4000.0)[it - n] }
    fun circle(i: Int, j: Int, k: Int): Circle? {
        val bx = xs[j] - xs[i]; val by = ys[j] - ys[i]
        val cx = xs[k] - xs[i]; val cy = ys[k] - ys[i]
        val d = 2 * (bx * cy - by * cx)
        if (d == 0.0) return null
        val x = (cy * (bx * bx + by * by) - by * (cx * cx + cy * cy)) / d
        val y = (bx * (cx * cx + cy * cy) - cx * (bx * bx + by * by)) / d
        return Circle(intArrayOf(i, j, k), xs[i] + x, ys[i] + y, x * x + y * y)
    }
    var circles = listOfNotNull(circle(n, n + 1, n + 2))
    for (p in 0 until n) {
        val (hit, kept) = circles.partition { (xs[p] - it.x) * (xs[p] - it.x) + (ys[p] - it.y) * (ys[p] - it.y) < it.r2 }
        // the outline of the hit triangles is connected with the new point
        val outline = LinkedHashSet<Pair<Int, Int>>()
        for (c in hit) for (e in 0 until 3) {
            val a = c.corners[e]; val b = c.corners[(e + 1) % 3]
            val side = minOf(a, b) to maxOf(a, b)
            if (!outline.add(side)) outline.remove(side)
        }
        circles = kept + outline.mapNotNull { (a, b) -> circle(a, b, p) }
    }
    return circles.map { it.corners }.filter { c -> c.all { it < n } }
}

/** The meadow at the bottom of the screen. Its upper edge at about [top] is uneven. */
internal fun DrawScope.meadow(top: Float, night: Boolean) {
    val random = Random(5)
    val painter = FacetPainter()
    val greens = Greens(night)
    val w = size.width
    val depth = size.height - top
    val unit = 1.dp.toPx()

    ground(painter, top, greens, night, random)
    val facets = ArrayList<Facet>()
    val stones = Stones.map { Placed(Offset(it.x * w, top + it.near * depth), (5.5f + 13f * it.near) * it.scale * unit, it.shape) }
    var laid = 0

    // tufts from back to front, with stones and flowers in between
    var y = top + unit
    while (y < size.height + 20f * unit) {
        while (laid < stones.size && stones[laid].foot.y <= y) {
            val stone = stones[laid++]
            val r = stone.r
            drawOval(greens.shadow.copy(alpha = 0.4f), Offset(stone.foot.x - r * 1.6f, stone.foot.y - r * 0.25f), Size(r * 2.9f, r * 0.8f))
            facets.stone(stone.foot.x, stone.foot.y, r, stone.shape, night, random)
            paint(painter, facets)
        }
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
            // no grass in front of the stones, except for its tips
            val covers = stones.any { abs(footX - it.foot.x) < it.r * 1.3f + length * 0.4f && footY > it.foot.y - it.r * 0.3f && footY - length * 0.75f < it.foot.y }
            if (!covers) {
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
