package com.kennzeichen.app.data.repository

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** One district or town on the map. [triangles] holds three point numbers per triangle. */
class MapRegion(
    val index: Int,
    val codes: List<String>,
    val bundesland: String,
    val name: String,
    val triangles: IntArray,
    val bounds: Rect
) {
    /** A place well inside the region, also if it surrounds a town: for pins and labels. */
    var middle = Offset.Zero
        internal set
}

/** Part of a border between two points; [right] is -1 on the outer border of Germany. */
class MapEdge(val a: Int, val b: Int, val left: Int, val right: Int)

/**
 * Germany as triangles, from assets/karte.txt (see tools/karte_build). Coordinates are kilometres from the
 * north-west corner, y points south, z is an invented height for the relief.
 */
class GermanyMap(
    val x: FloatArray, val y: FloatArray, val z: FloatArray,
    val regions: List<MapRegion>, val edges: List<MapEdge>
) {
    val width = x.max()
    val height = y.max()

    private val byCode: Map<String, List<MapRegion>> =
        regions.flatMap { region -> region.codes.map { it to region } }.groupBy({ it.first }, { it.second })

    init {
        val borders = Array(regions.size) { ArrayList<MapEdge>() }
        edges.forEach {
            borders[it.left] += it
            if (it.right >= 0) borders[it.right] += it
        }
        regions.forEach { it.middle = middleOf(it, borders[it.index]) }
    }

    /** Where a code is issued; empty for the special codes. */
    fun regionsOf(code: String): List<MapRegion> = byCode[code].orEmpty()

    /** Some towns lie on top of their district and come later in the list, so the last hit counts. */
    fun regionAt(place: Offset): MapRegion? = regions.lastOrNull { region ->
        region.bounds.contains(place) && region.triangles.indices.step(3).any { k ->
            val a = region.triangles[k]
            val b = region.triangles[k + 1]
            val c = region.triangles[k + 2]
            val s1 = side(a, b, place)
            val s2 = side(b, c, place)
            val s3 = side(c, a, place)
            (s1 >= 0 && s2 >= 0 && s3 >= 0) || (s1 <= 0 && s2 <= 0 && s3 <= 0)
        }
    }

    private fun side(a: Int, b: Int, p: Offset) = (x[b] - x[a]) * (p.y - y[a]) - (y[b] - y[a]) * (p.x - x[a])

    /** The triangle center that is farthest from the border, preferably near the center of the region. */
    private fun middleOf(region: MapRegion, border: List<MapEdge>): Offset {
        val t = region.triangles
        val centers = t.indices.step(3).map { k ->
            Offset((x[t[k]] + x[t[k + 1]] + x[t[k + 2]]) / 3, (y[t[k]] + y[t[k + 1]] + y[t[k + 2]]) / 3)
        }
        val areas = t.indices.step(3).map { k -> abs(side(t[k], t[k + 1], Offset(x[t[k + 2]], y[t[k + 2]]))) }
        val total = areas.sum()
        var balance = Offset.Zero
        centers.forEachIndexed { i, c -> balance += c * (areas[i] / total) }
        val candidates = if (regionContains(region, balance)) centers + balance else centers
        return candidates.maxByOrNull { c -> border.minOf { distance(c, it) } - (c - balance).getDistance() * 0.25f } ?: balance
    }

    private fun regionContains(region: MapRegion, p: Offset): Boolean = region.triangles.indices.step(3).any { k ->
        val t = region.triangles
        val s = listOf(side(t[k], t[k + 1], p), side(t[k + 1], t[k + 2], p), side(t[k + 2], t[k], p))
        s.all { it >= 0 } || s.all { it <= 0 }
    }

    private fun distance(p: Offset, edge: MapEdge): Float {
        val a = Offset(x[edge.a], y[edge.a])
        val way = Offset(x[edge.b], y[edge.b]) - a
        val t = (((p - a).x * way.x + (p - a).y * way.y) / way.getDistanceSquared().coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
        return (p - a - way * t).getDistance()
    }

    companion object {
        private val lock = Mutex()

        /** Null until [load] has finished once. */
        @Volatile
        var loaded: GermanyMap? = null
            private set

        suspend fun load(context: Context): GermanyMap = loaded ?: lock.withLock {
            loaded ?: withContext(Dispatchers.Default) {
                context.applicationContext.assets.open("karte.txt").bufferedReader().useLines { parse(it.toList()) }
            }.also { loaded = it }
        }

        fun parse(lines: List<String>): GermanyMap {
            val points = lines[0].split(' ')
            val count = points.size / 3
            val x = FloatArray(count) { points[it * 3].toFloat() }
            val y = FloatArray(count) { points[it * 3 + 1].toFloat() }
            val z = FloatArray(count) { points[it * 3 + 2].toFloat() }
            val regions = lines.filter { '|' in it }.mapIndexed { index, line ->
                val (codes, land, name, numbers) = line.split('|')
                val t = numbers.split(' ').map { it.toInt() }.toIntArray()
                val bounds = Rect(t.minOf { x[it] }, t.minOf { y[it] }, t.maxOf { x[it] }, t.maxOf { y[it] })
                MapRegion(index, codes.split(','), land, name, t, bounds)
            }
            val e = lines.first { it.startsWith("E ") }.substring(2).split(' ').map { it.toInt() }
            return GermanyMap(x, y, z, regions, List(e.size / 4) { MapEdge(e[it * 4], e[it * 4 + 1], e[it * 4 + 2], e[it * 4 + 3]) })
        }

        fun bounds(regions: List<MapRegion>): Rect = regions.map { it.bounds }.reduce { a, b ->
            Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
        }
    }
}
