package com.kennzeichen.app.ui.screen

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.kennzeichen.app.R
import com.kennzeichen.app.data.repository.GermanyMap
import com.kennzeichen.app.data.repository.MapRegion
import com.kennzeichen.app.ui.component.LicensePlate
import com.kennzeichen.app.ui.component.MapLines
import com.kennzeichen.app.ui.component.MapPicture
import com.kennzeichen.app.ui.component.MapTone
import com.kennzeichen.app.ui.component.PlayerBadge
import com.kennzeichen.app.ui.component.Sign
import com.kennzeichen.app.ui.component.at
import com.kennzeichen.app.ui.component.drawMap
import com.kennzeichen.app.ui.component.fitPlateHeight
import com.kennzeichen.app.ui.component.mix
import com.kennzeichen.app.ui.component.outlineRegions
import com.kennzeichen.app.ui.component.paintPicture
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.LocalSignTones
import com.kennzeichen.app.ui.theme.Outdoors
import com.kennzeichen.app.ui.theme.SignColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val MAX_ZOOM = 10f

/** Codes appear on the map from this zoom on. */
private const val LABEL_ZOOM = 1.8f

// ---- colors ------------------------------------------------------------------------------------------------

private fun missing(night: Boolean) =
    if (night) MapTone(Color(0xFF24334B), Color(0xFF364966)) else MapTone(Color(0xFFC3B797), Color(0xFFE6DDC4))

/** Bare paper without a find, half green while codes are missing, green when the region is complete. */
private fun progressTone(found: Int, all: Int, night: Boolean): MapTone = when {
    found == 0 -> missing(night)
    found < all -> missing(night).let { MapTone(it.shade, it.lit, 0.55f) }
    else -> MapTone(Color(0xFF55773A), Color(0xFFA9C060), 1f)
}

private fun playerTone(color: Color, night: Boolean): MapTone {
    val ink = Color(0xFF0B1424)
    return if (night) MapTone(mix(color, ink, 0.62f), mix(color, ink, 0.28f))
    else MapTone(mix(color, Color.Black, 0.28f), mix(color, Color.White, 0.22f))
}

private fun mapLines(night: Boolean, close: Boolean) = MapLines(
    district = if (night) Color(0xFF0D1626).copy(alpha = if (close) 0.8f else 0.4f) else Color(0xFFFFFBEF).copy(alpha = if (close) 0.87f else 0.4f),
    state = Color(if (night) 0xFFBFA970 else 0xFF6B5F43),
    districtWidth = if (close) 1.4f else 0.6f
)

/** For a find whose player is no longer known. */
private val Nobody = Color(0xFF9A9A94)

// ---- what is on the map ------------------------------------------------------------------------------------

/** Who found how many plates, for the legend of "Wer war's?". */
internal data class Finder(val name: String, val color: Color, val count: Int)

/** The finds of the album, sorted by region. */
internal class MapFinds(entries: List<AlbumEntry>, map: GermanyMap) {
    private val byCode = entries.associateBy { it.kuerzel }

    /** Codes of a region that are in the catalog. */
    private val codes: List<List<AlbumEntry>> = map.regions.map { region -> region.codes.mapNotNull { byCode[it] } }
    private val found: List<Int> = codes.map { list -> list.count { it.fund != null } }

    val regionsFound = found.count { it > 0 }
    val finders: List<Finder> = entries.mapNotNull { it.fund }
        .groupBy { it.playerName to (it.playerColor ?: Nobody) }
        .map { (who, finds) -> Finder(who.first, who.second, finds.size) }
        .sortedByDescending { it.count }

    /** The player with the most plates of a region; if there are several, the one who was there first. */
    private val owner: List<Color?> = codes.map { list ->
        list.mapNotNull { it.fund }
            .groupBy { it.playerName to (it.playerColor ?: Nobody) }
            .entries
            .sortedWith(compareByDescending<Map.Entry<Pair<String, Color>, List<AlbumFund>>> { it.value.size }.thenBy { e -> e.value.minOf { it.timestamp } })
            .firstOrNull()?.key?.second
    }

    fun codesOf(region: MapRegion) = codes[region.index]
    fun hasFind(region: MapRegion) = found[region.index] > 0

    fun tone(region: MapRegion, players: Boolean, night: Boolean): MapTone =
        if (players) owner[region.index]?.let { playerTone(it, night) } ?: missing(night)
        else progressTone(found[region.index], codes[region.index].size, night)

    /** Equal for equal looking maps, so that a finished picture can be used again. */
    fun look(players: Boolean): Any = if (players) owner else codes.indices.map { found[it] to codes[it].size }
}

// ---- pages -------------------------------------------------------------------------------------------------

/** Map on the page of a Bundesland. */
@Composable
internal fun StateMap(map: GermanyMap, finds: MapFinds, bundesland: String, modifier: Modifier = Modifier) {
    val night = LocalDayNight.current.night
    val regions = remember(map, bundesland) { map.regions.filter { it.bundesland == bundesland } }
    if (regions.isEmpty()) return
    val bounds = remember(regions) { GermanyMap.bounds(regions) }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // city states would look clumsy as large as the others
        val limit = if (regions.size < 3) 180.dp else 320.dp
        val height = minOf(limit, maxWidth * (bounds.height / bounds.width) + 12.dp)
        MapPicture(
            listOf("state", bundesland, night, finds.look(false)),
            Modifier.fillMaxWidth().height(height).semantics { contentDescription = "Karte von $bundesland" }
        ) {
            val edge = 6.dp.toPx()
            val scale = minOf((size.width - 2 * edge) / bounds.width, (size.height - 2 * edge) / bounds.height)
            val at = Offset(size.width / 2, size.height / 2) - bounds.center * scale
            drawMap(map, regions, at, scale, night, mapLines(night, close = true)) { finds.tone(it, false, night) }
        }
    }
}

/** Page with the whole of Germany. [onZoomed] tells whether one finger moves the map instead of turning the page. */
@Composable
internal fun MapPage(map: GermanyMap, finds: MapFinds, onSelect: (String) -> Unit, onZoomed: (Boolean) -> Unit) {
    var players by rememberSaveable { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val content: @Composable ColumnScope.(Modifier) -> Unit = { mapModifier ->
            PageHeader("Deutschlandkarte", "${finds.regionsFound} von ${map.regions.size}")
            Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
                Tab("Fortschritt", !players, Modifier.weight(1f)) { players = false }
                Tab("Wer war's?", players, Modifier.weight(1f)) { players = true }
            }
            ZoomMap(map, finds, players, onSelect, onZoomed, mapModifier.fillMaxWidth().padding(vertical = 8.dp))
            Legend(finds, players)
        }
        // too low for everything, for example in landscape: then the page scrolls
        if (maxHeight < 480.dp) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) { content(Modifier.height(320.dp)) }
        } else {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) { content(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Tab(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .heightIn(min = 48.dp)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp)
            .background(if (selected) colors.primary else colors.surfaceVariant, MaterialTheme.shapes.small)
            .heightIn(min = 40.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend(finds: MapFinds, players: Boolean) {
    val night = LocalDayNight.current.night
    val ink = MaterialTheme.colorScheme.onBackground
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)
    ) {
        if (players) {
            if (finds.finders.isEmpty()) {
                Text("Noch keine Kennzeichen eingeklebt.", style = MaterialTheme.typography.titleMedium, color = ink)
            }
            finds.finders.forEach { finder ->
                Row(Modifier.padding(vertical = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    PlayerBadge(finder.color, "${finder.count}")
                    Text(
                        finder.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 150.dp)
                    )
                }
            }
        } else {
            Swatch(progressTone(0, 2, night), "fehlt")
            Swatch(progressTone(1, 2, night), "angefangen")
            Swatch(progressTone(2, 2, night), "komplett")
        }
    }
}

@Composable
private fun Swatch(tone: MapTone, text: String) {
    val night = LocalDayNight.current.night
    Row(Modifier.padding(vertical = 4.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Canvas(Modifier.size(22.dp)) {
            fun corner(a: Offset, b: Offset, c: Offset, light: Float) =
                drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() }, tone.at(4f, light, night))
            val right = Offset(size.width, 0f)
            val bottom = Offset(0f, size.height)
            corner(Offset.Zero, right, bottom, 0.85f)
            corner(right, Offset(size.width, size.height), bottom, 0.4f)
        }
        Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
    }
}

// ---- map to zoom and tap ----------------------------------------------------------------------------------

/** Where the map lies: [zoom] 1 shows all of it, [at] is its north-west corner in pixels. */
private data class MapView(val zoom: Float, val at: Offset)

/** A finished picture of the map and the view it was drawn for. */
private class Shot(val image: ImageBitmap, val view: MapView, val look: Any)

@Composable
private fun ZoomMap(
    map: GermanyMap, finds: MapFinds, players: Boolean,
    onSelect: (String) -> Unit, onZoomed: (Boolean) -> Unit, modifier: Modifier
) {
    val night = LocalDayNight.current.night
    val density = LocalDensity.current
    var selected by rememberSaveable { mutableStateOf<Int?>(null) }
    val region = selected?.let { map.regions.getOrNull(it) }
    BackHandler(enabled = region != null) { selected = null }

    BoxWithConstraints(modifier) {
        val frame = Size(constraints.maxWidth.toFloat().coerceAtLeast(1f), constraints.maxHeight.toFloat().coerceAtLeast(1f))
        // pixels per kilometre at zoom 1, with some room for the shadow
        val base = with(density) { minOf((frame.width - 8.dp.toPx()) / map.width, (frame.height - 12.dp.toPx()) / map.height) }.coerceAtLeast(0.01f)
        fun limited(view: MapView): MapView {
            val wide = map.width * base * view.zoom
            val high = map.height * base * view.zoom
            // an axis on which the map is smaller than the frame stays centered
            fun axis(at: Float, map: Float, frame: Float) =
                if (map <= frame) (frame - map) / 2 else at.coerceIn(frame * 0.7f - map, frame * 0.3f)
            return if (view.zoom <= 1.01f) MapView(1f, Offset((frame.width - wide) / 2, (frame.height - high) / 2))
            else MapView(view.zoom, Offset(axis(view.at.x, wide, frame.width), axis(view.at.y, high, frame.height)))
        }

        val whole = limited(MapView(1f, Offset.Zero))
        var view by remember(frame) { mutableStateOf(whole) }
        val zoomed = view.zoom > 1f
        val tellZoomed by rememberUpdatedState(onZoomed)
        LaunchedEffect(zoomed) { tellZoomed(zoomed) }

        fun zoomTo(center: Offset, factor: Float, pan: Offset = Offset.Zero) {
            val zoom = (view.zoom * factor).coerceIn(1f, MAX_ZOOM)
            view = limited(MapView(zoom, center + pan - (center - view.at) * (zoom / view.zoom)))
        }

        // the last sharp picture follows the fingers; a new one is drawn as soon as they rest
        val look = remember(finds, players, night) { listOf(finds.look(players), players, night) }
        var overview by remember(frame) { mutableStateOf<Shot?>(null) }
        var detail by remember(frame) { mutableStateOf<Shot?>(null) }
        suspend fun shoot(target: MapView): Shot {
            val image = paintPicture(density, frame.width.toInt(), frame.height.toInt()) {
                drawMap(map, map.regions, target.at, base * target.zoom, night, mapLines(night, close = target.zoom > LABEL_ZOOM)) {
                    finds.tone(it, players, night)
                }
            }
            return Shot(image, target, look)
        }
        LaunchedEffect(frame, look) { overview = shoot(whole) }
        LaunchedEffect(frame, look, view) {
            if (view.zoom <= 1f) {
                detail = null
            } else if (detail?.view != view || detail?.look != look) {
                delay(120)
                detail = shoot(view)
            }
        }

        val scope = rememberCoroutineScope()
        val animate: (MapView) -> Unit = { target ->
            val from = view
            scope.launch {
                val steps = 14
                for (i in 1..steps) {
                    val t = (i / steps.toFloat()).let { it * it * (3 - 2 * it) }
                    val zoom = from.zoom + (target.zoom - from.zoom) * t
                    view = if (i == steps) target else MapView(zoom, from.at + (target.at - from.at) * t)
                    delay(16)
                }
            }
        }

        val font = LocalContext.current.let { remember { ResourcesCompat.getFont(it, R.font.ddin_condensed_bold) } }
        val labels = remember(font, density) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = font
                textSize = with(density) { 19.dp.toPx() }
                textAlign = Paint.Align.CENTER
            }
        }
        val outline = MaterialTheme.colorScheme.outline
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = "Deutschlandkarte, in ${finds.regionsFound} von ${map.regions.size} Gebieten etwas gefunden. " +
                        "Mit zwei Fingern vergrößern, Gebiet antippen."
                }
                .pointerInput(frame) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var moved = Offset.Zero
                        var moving = false
                        do {
                            val event = awaitPointerEvent()
                            val fingers = event.changes.count { it.pressed }
                            val pan = event.calculatePan()
                            moved += pan
                            // one finger only moves an enlarged map, otherwise it turns the page
                            if (fingers >= 2 || (view.zoom > 1f && moved.getDistance() > viewConfiguration.touchSlop)) moving = true
                            if (moving && (fingers >= 2 || view.zoom > 1f)) {
                                val center = event.calculateCentroid(useCurrent = false)
                                if (center != Offset.Unspecified) zoomTo(center, event.calculateZoom(), pan)
                            }
                            // also after a pinch that ended at zoom 1, so that the page does not turn by accident
                            if (moving) event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(frame, map) {
                    detectTapGestures(
                        onDoubleTap = { place ->
                            val zoom = (view.zoom * 2.5f).coerceAtMost(MAX_ZOOM)
                            animate(limited(MapView(zoom, place - (place - view.at) * (zoom / view.zoom))))
                        },
                        onTap = { place ->
                            val hit = map.regionAt((place - view.at) / (base * view.zoom))
                            selected = hit?.index?.takeIf { it != selected }
                        }
                    )
                }
                .clipToBounds()
        ) {
            val current = view
            fun show(shot: Shot) {
                val factor = current.zoom / shot.view.zoom
                val corner = current.at - shot.view.at * factor
                drawImage(
                    shot.image,
                    dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()),
                    dstSize = IntSize((shot.image.width * factor).roundToInt(), (shot.image.height * factor).roundToInt())
                )
            }
            val sharp = detail
            if (sharp?.view != current) overview?.let { show(it) }
            sharp?.let { show(it) }

            val scale = base * current.zoom
            if (region != null) {
                outlineRegions(map, listOf(region), current.at, scale, Color.White, 6.dp.toPx())
                outlineRegions(map, listOf(region), current.at, scale, SignColors.Red, 3.dp.toPx())
            }
            // labels lie above the outline, which may surround a town inside of the region
            if (current.zoom > LABEL_ZOOM) drawCodes(map, finds, current.at, scale, night, labels)
            if (current.zoom > 1f) drawRoundRect(outline, cornerRadius = CornerRadius(4.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        }

        // the sign opens on the other half, so that it does not cover the region
        val low = region != null && view.at.y + region.middle.y * base * view.zoom > frame.height * 0.52f
        if (zoomed) {
            Box(
                Modifier
                    .align(if (low) Alignment.BottomEnd else Alignment.TopEnd)
                    .padding(8.dp)
                    .heightIn(min = 48.dp)
                    .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                    .clickable(role = Role.Button) { animate(whole) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Ganze Karte", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
        if (region != null) {
            RegionSign(
                region, finds.codesOf(region), onSelect,
                Modifier.align(if (low) Alignment.TopCenter else Alignment.BottomCenter).padding(10.dp).heightIn(max = maxHeight * 0.55f)
            )
        }
    }
}

/** Writes the current code on every region that is large enough for it. */
private fun DrawScope.drawCodes(map: GermanyMap, finds: MapFinds, at: Offset, scale: Float, night: Boolean, paint: Paint) {
    val used = ArrayList<Rect>()
    val half = paint.textSize / 2
    drawIntoCanvas { canvas ->
        map.regions.forEach { region ->
            val middle = at + region.middle * scale
            if (middle.x < -half || middle.y < -half || middle.x > size.width + half || middle.y > size.height + half) return@forEach
            val code = region.codes[0]
            val width = paint.measureText(code)
            val box = Rect(middle.x - width / 2, middle.y - half, middle.x + width / 2, middle.y + half)
            if (width > region.bounds.width * scale * 0.9f || used.any { it.overlaps(box) }) return@forEach
            used += box
            val found = finds.hasFind(region)
            val color = if (night) Color(0xFFF1E9D2).copy(alpha = if (found) 1f else 0.55f) else Color(0xFF1E1E1E).copy(alpha = if (found) 0.95f else 0.5f)
            paint.color = color.toArgb()
            canvas.nativeCanvas.drawText(code, middle.x, middle.y + paint.textSize * 0.34f, paint)
        }
    }
}

/** Town sign that opens when a region is tapped: its plates, the missing ones as empty fields. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegionSign(region: MapRegion, codes: List<AlbumEntry>, onSelect: (String) -> Unit, modifier: Modifier) = Outdoors {
    val tones = LocalSignTones.current
    Sign(tones.yellow, tones.onYellow, modifier.widthIn(max = 340.dp).fillMaxWidth()) {
        Column(
            // taps beside a plate do not reach the map
            Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { } }.padding(8.dp).verticalScroll(rememberScrollState()).padding(8.dp),
            Arrangement.spacedBy(4.dp),
            Alignment.CenterHorizontally
        ) {
            FittingText(region.name, MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text("${codes.count { it.fund != null }} von ${codes.size} gefunden", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                codes.sortedBy { it.fund == null }.forEach { entry ->
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { onSelect(entry.kuerzel) }
                            .semantics { contentDescription = entry.kuerzel + if (entry.fund != null) ", gefunden" else ", fehlt" },
                        contentAlignment = Alignment.Center
                    ) {
                        if (entry.fund != null) {
                            LicensePlate(entry.kuerzel, fitPlateHeight(entry.kuerzel, 110.dp, 38.dp, false))
                        } else {
                            val pale = tones.onYellow.copy(alpha = 0.65f)
                            Box(
                                Modifier.size(78.dp, 38.dp).drawBehind {
                                    val dashes = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                                    drawRoundRect(pale, cornerRadius = CornerRadius(4.dp.toPx()), style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
                                },
                                contentAlignment = Alignment.Center
                            ) { Text(entry.kuerzel, style = MaterialTheme.typography.titleMedium, color = pale, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}
