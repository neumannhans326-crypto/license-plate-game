package com.kennzeichen.app.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/*
 * Low poly forest edge: broadleaf trees with one dented crown each, conifers made of stacked cones and some
 * bushes. It is part of the landscape picture, so it is calculated and drawn only once.
 */

private enum class Kind { BROADLEAF, CONIFER, BUSH }

private val CrownBall by lazy { Ball(3) }
private val SmallBall by lazy { Ball(2) }

/** The three tones of one tree, from the shaded to the sunny side. */
private class Tones(val shade: Color, val middle: Color, val lit: Color) {
    fun at(light: Float) =
        if (light < 0.5f) mix(shade, middle, (light / 0.5f).coerceIn(0f, 1f))
        else mix(middle, lit, ((light - 0.5f) / 0.5f).coerceIn(0f, 1f))
}

private val DayGreens = listOf(0xFF5E7A62, 0xFF46633F, 0xFF667640, 0xFF3F625A, 0xFF536F46).map { Color(it) }
private val NightGreens = listOf(0xFF0E1721, 0xFF0B121A, 0xFF0F1A20).map { Color(it) }

private fun air(night: Boolean) = if (night) Color(0xFF1B2838) else Color(0xFF9DB4B4)

private fun tones(night: Boolean, haze: Float, bush: Boolean, random: Random): Tones {
    val greens = if (night) NightGreens else DayGreens
    // bushes without the bluest tones, which would look like stones
    val green = greens[random.nextInt(if (bush) 3 else greens.size)]
    val air = air(night)
    // by night only a faint shimmer of the moon
    val shade = if (night) mix(green, Color.Black, 0.3f) else mix(green, Color(0xFF142A30), 0.55f)
    val lit = if (night) mix(green, Color(0xFF5F7896), 0.22f) else mix(green, Color(0xFFCBD078), 0.5f)
    return Tones(mix(shade, air, haze), mix(green, air, haze), mix(lit, air, haze))
}

/** Adds the triangle if it faces the viewer. [inside] is a point behind it, which tells its front from its back. */
private fun MutableList<Facet>.face(a: Vec, b: Vec, c: Vec, inside: Vec, tones: Tones, random: Random) {
    var normal = (b - a).cross(c - a).unit()
    if (normal.dot(a + b + c - inside * 3f) < 0f) normal = normal * -1f
    if (normal.z <= 0f) return
    val light = 0.12f + 0.72f * normal.dot(Sun).coerceAtLeast(0f) + 0.22f * normal.y + (random.nextFloat() - 0.5f) * 0.14f
    add(Facet(a, b, c, tones.at(light).toArgb()))
}

/** Crown or bush: one ball, stretched to [rx] and [ry] around the height [y], with a few soft bulges and dents. */
private fun crown(mesh: Ball, y: Float, rx: Float, ry: Float, tones: Tones, random: Random): MutableList<Facet> {
    val turn = random.nextFloat() * 6.28f
    val tilt = random.nextFloat() * 6.28f
    val turnCos = cos(turn); val turnSin = sin(turn)
    val tiltCos = cos(tilt); val tiltSin = sin(tilt)
    val bulges = List(4) {
        Vec(random.nextFloat() * 2f - 1f, random.nextFloat() * 1.6f - 0.5f, random.nextFloat() * 2f - 1f).unit()
    }
    val points = mesh.corners.map { p ->
        val x = p.x * turnCos - p.z * turnSin
        val z = p.x * turnSin + p.z * turnCos
        val way = Vec(x, p.y * tiltCos - z * tiltSin, p.y * tiltSin + z * tiltCos)
        var r = 0.8f + random.nextFloat() * 0.18f
        for (bulge in bulges) {
            val near = way.dot(bulge).coerceAtLeast(0f)
            r += 0.3f * near * near * near * near
        }
        // flatter underneath than on top
        Vec(way.x * rx * r, y + way.y * ry * r * (if (way.y < 0f) 0.82f else 1f), way.z * rx * r)
    }
    val center = Vec(0f, y, 0f)
    val facets = ArrayList<Facet>()
    mesh.faces.forEach { (i, j, k) -> facets.face(points[i], points[j], points[k], center, tones, random) }
    return facets
}

/** One tier of a conifer: a cone with a jagged lower edge, from [bottom] up to [top]. */
private fun cone(bottom: Float, top: Float, r: Float, tones: Tones, random: Random): MutableList<Facet> {
    val corners = 12
    val turn = random.nextFloat() * 6.28f
    val height = top - bottom
    fun ring(radius: Float, y: Float, i: Int, shift: Float): Vec {
        val angle = turn + (i + shift) * 6.2832f / corners
        return Vec(cos(angle) * radius, y, sin(angle) * radius)
    }
    val edge = List(corners) { i ->
        val tip = i % 2 == 0
        ring(
            r * (if (tip) 1f else 0.74f) * (0.9f + random.nextFloat() * 0.2f),
            bottom + height * ((if (tip) -0.04f else 0.1f) + (random.nextFloat() - 0.5f) * 0.08f), i, 0f
        )
    }
    val waist = List(corners) { i ->
        ring(r * 0.52f * (0.88f + random.nextFloat() * 0.24f), bottom + height * (0.45f + (random.nextFloat() - 0.5f) * 0.1f), i, 0.5f)
    }
    val apex = Vec((random.nextFloat() - 0.5f) * r * 0.12f, top, 0f)
    val inside = Vec(0f, bottom + height * 0.25f, 0f)
    val facets = ArrayList<Facet>()
    for (i in 0 until corners) {
        val next = (i + 1) % corners
        facets.face(edge[i], edge[next], waist[i], inside, tones, random)
        facets.face(waist[i], edge[next], waist[next], inside, tones, random)
        facets.face(waist[i], waist[next], apex, inside, tones, random)
    }
    return facets
}

/** Short tapering trunk up to the height [top]. */
private fun trunk(r: Float, top: Float, tones: Tones, random: Random): MutableList<Facet> {
    val facets = ArrayList<Facet>()
    val inside = Vec(0f, top / 2f, 0f)
    fun corner(i: Int, y: Float, radius: Float) = Vec(cos(i * 1.0472f + 0.3f) * radius, y, sin(i * 1.0472f + 0.3f) * radius)
    for (i in 0 until 6) {
        val a = corner(i, -0.02f, r); val b = corner(i + 1, -0.02f, r)
        val c = corner(i, top, r * 0.65f); val d = corner(i + 1, top, r * 0.65f)
        facets.face(a, b, c, inside, tones, random)
        facets.face(b, d, c, inside, tones, random)
    }
    return facets
}

/** One tree or bush with its foot at [foot], [height] pixels tall. [haze] from 0 to 1 moves it into the distance. */
private fun DrawScope.tree(
    painter: FacetPainter, kind: Kind, foot: Offset, height: Float, night: Boolean, haze: Float, random: Random
) {
    val tones = tones(night, haze, kind == Kind.BUSH, random)
    val width = when (kind) {
        Kind.BROADLEAF -> 0.3f + random.nextFloat() * 0.1f
        Kind.CONIFER -> 0.25f + random.nextFloat() * 0.07f
        Kind.BUSH -> 0.7f + random.nextFloat() * 0.3f
    }
    val spread = width * height
    if (foot.x + spread * 1.6f < 0f || foot.x - spread * 1.6f > size.width) return

    // soft shadow on the ground
    val shadow = Color.Black.copy(alpha = (if (night) 0.22f else 0.11f) * (1f - haze))
    for (grow in listOf(1.35f, 0.9f)) {
        drawOval(shadow, Offset(foot.x - spread * (grow + 0.15f), foot.y - height * 0.045f * grow), Size(spread * grow * 2f, height * 0.1f * grow))
    }

    val wood = if (night) Color(0xFF0B0E13) else Color(0xFF5C4A38)
    val bark = Tones(
        mix(mix(wood, Color.Black, 0.4f), air(night), haze), mix(wood, air(night), haze),
        mix(mix(wood, Color(0xFFD8BC8C), if (night) 0.05f else 0.35f), air(night), haze)
    )
    // parts from bottom to top, each one covers the one before
    val parts = when (kind) {
        Kind.BROADLEAF -> listOf(
            trunk(0.05f, 0.4f, bark, random),
            crown(if (haze > 0f) SmallBall else CrownBall, 0.57f, width * 0.95f, 0.37f + random.nextFloat() * 0.05f, tones, random)
        )
        Kind.CONIFER -> {
            val trunk = trunk(0.045f, 0.2f, bark, random)
            if (random.nextBoolean()) listOf(
                trunk, cone(0.12f, 0.56f, width, tones, random), cone(0.36f, 0.78f, width * 0.8f, tones, random),
                cone(0.58f, 1f, width * 0.6f, tones, random)
            ) else listOf(trunk, cone(0.13f, 0.68f, width, tones, random), cone(0.45f, 1f, width * 0.72f, tones, random))
        }
        Kind.BUSH -> listOf(crown(SmallBall, 0.4f, width, 0.55f, tones, random))
    }
    drawIntoCanvas { canvas -> parts.forEach { painter.draw(canvas.nativeCanvas, it, foot, height) } }
}

/**
 * A row of trees along [base]. Height and distance to the neighbour vary, now and then there is a gap, and
 * conifers and broadleaf trees stand in small groups.
 */
private fun DrawScope.row(
    painter: FacetPainter, base: Float, lowest: Float, highest: Float, night: Boolean, haze: Float, gaps: Float, random: Random
) {
    var x = -random.nextFloat() * highest * size.height * 0.5f
    var kind = Kind.BROADLEAF
    while (x < size.width + highest * size.height * 0.3f) {
        if (random.nextFloat() < 0.45f) kind = if (kind == Kind.CONIFER) Kind.BROADLEAF else Kind.CONIFER
        val height = (lowest + (highest - lowest) * random.nextFloat()) * size.height
        val foot = Offset(x, base + (random.nextFloat() - 0.5f) * size.height * 0.004f)
        tree(painter, kind, foot, height, night, haze, random)
        x += height * (0.32f + random.nextFloat() * 0.42f)
        if (random.nextFloat() < gaps) x += height * (0.5f + random.nextFloat() * 0.7f)
    }
}

/** The forest edge on the [horizon]: a hazy row behind, the trees in front and some bushes at their feet. */
internal fun DrawScope.trees(horizon: Float, night: Boolean) {
    // own random numbers: changing the trees does not change stubble and grass
    val random = Random(21)
    val painter = FacetPainter()
    val h = size.height
    row(painter, horizon + h * 0.0015f, 0.022f, 0.037f, night, 0.4f, 0.05f, random)
    row(painter, horizon + h * 0.006f, 0.033f, 0.059f, night, 0f, 0.2f, random)
    var x = random.nextFloat() * size.width * 0.1f
    while (x < size.width) {
        val height = h * (0.008f + random.nextFloat() * 0.008f)
        tree(painter, Kind.BUSH, Offset(x, horizon + h * (0.007f + random.nextFloat() * 0.003f)), height, night, 0f, random)
        // bushes often come in pairs
        x += if (random.nextFloat() < 0.35f) height * 1.2f else size.width * (0.07f + random.nextFloat() * 0.17f)
    }
}
