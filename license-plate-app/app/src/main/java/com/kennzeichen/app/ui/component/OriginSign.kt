package com.kennzeichen.app.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.data.repository.GermanyMap
import com.kennzeichen.app.data.repository.MapRegion
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.SignColors

/** Brown sign, like the ones for sights along the motorway: where a plate comes from. */
@Composable
fun OriginSign(code: String, bundesland: String, modifier: Modifier = Modifier) {
    val night = LocalDayNight.current.night
    val map = rememberGermanyMap()
    // special codes are valid in a whole state or in all of Germany
    val regions = remember(map, code) { map?.regionsOf(code).orEmpty() }
    val special = map != null && regions.isEmpty()
    val title = when {
        !special -> "Hier kommt es her"
        bundesland == "bundesweit" -> "Gilt in ganz Deutschland"
        else -> "Gilt in ganz $bundesland"
    }
    Sign(Color(if (night) 0xFF3A2314 else 0xFF6B3F22), Color(if (night) 0xFFC9C2B2 else 0xFFF4F3EE), modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            val space = Modifier.padding(top = 6.dp).fillMaxWidth().height(282.dp)
            if (map == null) {
                Spacer(space)
            } else {
                val places = regions.joinToString(" und ") { it.name }.ifEmpty { title }
                MapPicture(Triple("origin", code, night), space.semantics { contentDescription = "Karte: $places" }) {
                    if (special) wholeArea(map, bundesland, night) else origin(map, regions, night)
                }
            }
        }
    }
}

private fun highlight(night: Boolean) =
    if (night) MapTone(Color(0xFFA9720C), Color(0xFFF4BD3A)) else MapTone(Color(0xFFE09400), Color(0xFFFFD24A))

private fun plain(night: Boolean) =
    if (night) MapTone(Color(0xFF6E6A5C), Color(0xFF9A9583)) else MapTone(Color(0xFFCFC8B0), Color(0xFFF7F1DF))

private fun red(night: Boolean) = if (night) Color(0xFF8F1A13) else SignColors.Red

private fun lines(night: Boolean) = MapLines(Color.Transparent, Color(if (night) 0xFF2C1A0E else 0xFF7A5636))

private fun DrawScope.wholeArea(map: GermanyMap, bundesland: String, night: Boolean) {
    val scale = minOf((size.height - 6.dp.toPx()) / map.height, size.width / map.width)
    val at = Offset((size.width - map.width * scale) / 2, (size.height - map.height * scale) / 2)
    val bright = highlight(night)
    val pale = plain(night)
    drawMap(map, map.regions, at, scale, night, lines(night)) {
        if (bundesland == "bundesweit" || it.bundesland == bundesland) bright else pale
    }
}

/** Germany with a pin on the left, the region under a magnifying glass on the right. */
private fun DrawScope.origin(map: GermanyMap, regions: List<MapRegion>, night: Boolean) {
    val scale = minOf((size.height - 6.dp.toPx()) / map.height, size.width * 0.6f / map.width)
    val at = Offset(0f, (size.height - map.height * scale) / 2)
    val bright = highlight(night)
    val pale = plain(night)
    val state = MapTone(mix(pale.shade, bright.lit, 0.3f), mix(pale.lit, bright.lit, 0.3f))
    val lands = regions.map { it.bundesland }.toSet()
    drawMap(map, map.regions, at, scale, night, lines(night)) {
        if (it in regions) bright else if (it.bundesland in lands) state else pale
    }
    outlineRegions(map, regions, at, scale, red(night), 1.6.dp.toPx())

    // regions far apart do not fit under one glass: then it shows the first one
    val all = GermanyMap.bounds(regions)
    val together = maxOf(all.width, all.height) < 130f
    val shown = if (together) all else regions[0].bounds
    val tip = at + (if (together && regions.size > 1) regions.minByOrNull { (it.middle - all.center).getDistance() }!! else regions[0]).middle * scale
    val side = size.width - map.width * scale
    val r = minOf(side / 2 - 5.dp.toPx(), size.height / 2 - 4.dp.toPx(), 74.dp.toPx())
    // the glass keeps away from the place it shows
    val south = tip.y > size.height / 2
    val glass = Offset(size.width - side / 2 + 2.dp.toPx(), if (south) r + 6.dp.toPx() else size.height - r - 6.dp.toPx())
    magnifier(map, regions, shown, tip, glass, r, night)
    if (together) mapPin(tip, 8.dp.toPx(), night) else regions.forEach { mapPin(at + it.middle * scale, 8.dp.toPx(), night) }
}

private fun DrawScope.magnifier(
    map: GermanyMap, regions: List<MapRegion>, shown: Rect, tip: Offset, center: Offset, r: Float, night: Boolean
) {
    val zoom = r * 1.15f / maxOf(shown.width, shown.height, 55f)
    val at = center - shown.center * zoom
    val white = Color(if (night) 0xFFC9C2B2 else 0xFFF4F3EE)
    // the beam from the place on the map to the glass
    val way = center - tip
    val edge = Offset(-way.y, way.x) / way.getDistance() * r * 0.97f
    val beam = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo((center + edge).x, (center + edge).y)
        lineTo((center - edge).x, (center - edge).y)
        close()
    }
    drawPath(beam, white.copy(alpha = if (night) 0.12f else 0.22f))
    drawCircle(Color.Black.copy(alpha = 0.25f), r + 3.dp.toPx(), center + Offset(1.dp.toPx(), 4.dp.toPx()))
    // sea and neighbouring countries
    drawCircle(Color(if (night) 0xFF20344B else 0xFFA9C8DA), r, center)
    clipPath(Path().apply { addOval(Rect(center, r)) }) {
        val bright = highlight(night)
        val around = if (night) MapTone(Color(0xFF24382C), Color(0xFF3C5644), 0.6f) else MapTone(Color(0xFF55773A), Color(0xFFA9C060), 0.8f)
        drawMap(map, map.regions, at, zoom, night, MapLines(white.copy(alpha = 0.55f), white, 1f), shadow = false) {
            if (it in regions) bright else around
        }
        outlineRegions(map, regions, at, zoom, red(night), 2.5.dp.toPx())
    }
    drawCircle(white, r, center, style = Stroke(4.dp.toPx()))
}
