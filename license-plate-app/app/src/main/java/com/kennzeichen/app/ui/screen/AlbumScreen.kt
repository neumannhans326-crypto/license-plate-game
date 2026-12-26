package com.kennzeichen.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.kennzeichen.app.data.repository.CodeFacts
import com.kennzeichen.app.data.repository.GermanyMap
import com.kennzeichen.app.ui.component.LicensePlate
import com.kennzeichen.app.ui.component.PlateFrame
import com.kennzeichen.app.ui.component.Sign
import com.kennzeichen.app.ui.component.fitPlateHeight
import com.kennzeichen.app.ui.component.paper
import com.kennzeichen.app.ui.component.plateTextStyle
import com.kennzeichen.app.ui.component.rememberGermanyMap
import com.kennzeichen.app.ui.formatFoundAt
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.LocalSignTones
import com.kennzeichen.app.ui.theme.Outdoors
import com.kennzeichen.app.ui.theme.StatusBarIcons
import java.text.Collator
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.launch

/** Pager index of the map; the pages with plates begin at [FIRST_PAGE]. */
private const val MAP_PAGE = 1
private const val FIRST_PAGE = 2
private const val MAP_TITLE = "Deutschlandkarte"

private const val SOURCES = "Karte, Einwohner und Fläche: © Bundesamt für Kartographie und Geodäsie 2026, " +
    "Datenquellen: Kraftfahrt-Bundesamt, Flensburg, und Statistisches Bundesamt; Grenzen vereinfacht, Berge frei erfunden. " +
    "Fahrzeuge: Kraftfahrt-Bundesamt (FZ 1, 1.1.2026) und Hochschule Heilbronn, eigene Berechnung. " +
    "Datenlizenz Deutschland, Namensnennung, Version 2.0 (govdata.de/dl-de/by-2-0)."

/** One page of the album with plates. */
private class AlbumPage(val key: String, val title: String, val entries: List<AlbumEntry>, val bundesland: String? = null) {
    val found = entries.count { it.fund != null }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumScreen(
    entries: List<AlbumEntry>,
    onBack: () -> Unit,
    onWikipedia: (String) -> Unit,
    onRemove: (AlbumFund) -> Unit
) {
    var selectedCode by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }

    // "Zuletzt gefunden" first, then one page per Bundesland; the table of contents and the map come before them
    val pages = remember(entries) {
        val collator = Collator.getInstance(Locale.GERMANY)
        val recent = entries.filter { it.fund != null }.sortedByDescending { it.fund?.timestamp }
        val regions = entries.groupBy { it.bundesland }
            .toList()
            .sortedWith { a, b ->
                val last = (a.first == "bundesweit").compareTo(b.first == "bundesweit")
                if (last != 0) last else collator.compare(a.first, b.first)
            }
            .map { (name, list) ->
                AlbumPage(
                    key = "land:$name",
                    title = if (name == "bundesweit") "Bundesweit" else name,
                    entries = list.sortedWith { a, b -> collator.compare(a.kuerzel, b.kuerzel) },
                    bundesland = name.takeIf { it != "bundesweit" }
                )
            }
        listOf(AlbumPage("recent", "Zuletzt gefunden", recent)) + regions
    }
    // contents, map, then the pages with plates
    val pageCount = pages.size + FIRST_PAGE
    val pager = rememberPagerState { pageCount }
    val map = rememberGermanyMap()
    val finds = remember(entries, map) { map?.let { MapFinds(entries, it) } }
    var mapZoomed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    BackHandler {
        if (pager.currentPage > 0) scope.launch { pager.scrollToPage(0) } else onBack()
    }
    StatusBarIcons(dark = !LocalDayNight.current.night)

    val ink = MaterialTheme.colorScheme.onBackground
    Box(Modifier.fillMaxSize().paper()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onBack),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text("‹ Spielerliste", style = MaterialTheme.typography.titleMedium, color = ink)
                }
                Text(
                    "${pages.first().entries.size} von ${entries.size}",
                    style = MaterialTheme.typography.titleMedium,
                    color = ink
                )
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                // one finger moves the enlarged map
                userScrollEnabled = !(mapZoomed && pager.currentPage == MAP_PAGE),
                key = { index ->
                    when (index) {
                        0 -> "toc"
                        MAP_PAGE -> "map"
                        else -> pages.getOrNull(index - FIRST_PAGE)?.key ?: index
                    }
                }
            ) { index ->
                when (index) {
                    0 -> Contents(
                        pages,
                        mapCount = if (map != null && finds != null) "${finds.regionsFound} von ${map.regions.size}" else ""
                    ) { target -> scope.launch { pager.scrollToPage(target) } }
                    MAP_PAGE -> if (map != null && finds != null) {
                        MapPage(map, finds, onSelect = { selectedCode = it }, onZoomed = { mapZoomed = it })
                    }
                    else -> pages.getOrNull(index - FIRST_PAGE)?.let { page ->
                        StickerPage(page, map, finds) { selectedCode = it }
                    }
                }
            }
            val current = pager.currentPage
            fun title(index: Int) = when (index) {
                0 -> "Sammelalbum"
                MAP_PAGE -> MAP_TITLE
                else -> pages.getOrNull(index - FIRST_PAGE)?.title.orEmpty()
            }
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp)) {
                PageLink(
                    text = if (current > 0) "‹ " + title(current - 1) else "",
                    align = Alignment.CenterStart,
                    enabled = current > 0,
                    modifier = Modifier.weight(1f)
                ) { scope.launch { pager.animateScrollToPage(current - 1) } }
                PageLink(
                    text = if (current < pageCount - 1) title(current + 1) + " ›" else "",
                    align = Alignment.CenterEnd,
                    enabled = current < pageCount - 1,
                    modifier = Modifier.weight(1f)
                ) { scope.launch { pager.animateScrollToPage(current + 1) } }
            }
        }
    }

    val selected = remember(entries, selectedCode) { entries.firstOrNull { it.kuerzel == selectedCode } }
    val fund = selected?.fund
    if (selected != null && fund != null && confirmRemove) {
        RemoveDialog(
            selected,
            fund,
            onCancel = { confirmRemove = false },
            onConfirm = {
                confirmRemove = false
                selectedCode = null
                onRemove(fund)
            }
        )
    } else if (selected != null) {
        PlateDialog(
            selected,
            onDismiss = { selectedCode = null },
            onWikipedia = onWikipedia,
            onRemove = { confirmRemove = true }
        )
    }
}

@Composable
private fun PageLink(text: String, align: Alignment, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 4.dp),
        contentAlignment = align
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Table of contents. [onOpen] gets the pager index of the chosen page. */
@Composable
private fun Contents(pages: List<AlbumPage>, mapCount: String, onOpen: (Int) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp)
    ) {
        item(key = "header") { PageHeader("Sammelalbum", "") }
        item(key = "map") { ContentsLine(MAP_TITLE, mapCount) { onOpen(MAP_PAGE) } }
        itemsIndexed(pages, key = { _, page -> page.key }) { index, page ->
            val count = if (index == 0) "${page.found}" else "${page.found} von ${page.entries.size}"
            ContentsLine(page.title, count) { onOpen(index + FIRST_PAGE) }
        }
        // the licences of the data ask for this
        item(key = "sources") {
            Text(
                SOURCES,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 16.dp)
            )
        }
    }
}

@Composable
private fun ContentsLine(title: String, count: String, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // the count is measured first, so a long name wraps and never squeezes it
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(title.breakable(), style = MaterialTheme.typography.titleMedium, color = ink)
            val dots = if (LocalDayNight.current.night) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outline
            }
            Canvas(Modifier.weight(1f).height(2.dp).padding(horizontal = 6.dp)) {
                drawLine(
                    dots,
                    Offset(0f, size.height / 2),
                    Offset(size.width, size.height / 2),
                    2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))
                )
            }
        }
        Text(count, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1)
    }
}

/** Headline with a count on the same baseline, or below if both do not fit, and a thick line. */
@OptIn(ExperimentalTextApi::class)
@Composable
internal fun PageHeader(title: String, count: String) {
    val ink = MaterialTheme.colorScheme.onBackground
    val titleStyle = MaterialTheme.typography.headlineLarge
    val countStyle = MaterialTheme.typography.titleLarge
    val measurer = rememberTextMeasurer()
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val needed = measurer.measure(AnnotatedString(title), titleStyle).size.width +
                measurer.measure(AnnotatedString(count), countStyle).size.width +
                with(LocalDensity.current) { 16.dp.roundToPx() }
            if (needed <= constraints.maxWidth) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(title, style = titleStyle, color = ink, modifier = Modifier.alignByBaseline())
                    Text(count, style = countStyle, color = ink, modifier = Modifier.alignByBaseline())
                }
            } else {
                Column(Modifier.fillMaxWidth()) {
                    FittingText(title, titleStyle.copy(color = ink))
                    if (count.isNotEmpty()) Text(count, style = countStyle, color = ink)
                }
            }
        }
        // the rule under the headline is printed in gold on the dark page
        val rule = if (LocalDayNight.current.night) MaterialTheme.colorScheme.secondary else ink
        Box(Modifier.fillMaxWidth().height(4.dp).background(rule))
    }
}

@Composable
private fun StickerPage(page: AlbumPage, map: GermanyMap?, finds: MapFinds?, onSelect: (String) -> Unit) {
    val recent = page.key == "recent"
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
            PageHeader(page.title, if (recent) "" else "${page.found} von ${page.entries.size}")
        }
        if (map != null && finds != null && page.bundesland != null) {
            item(key = "map", span = { GridItemSpan(maxLineSpan) }, contentType = "map") {
                StateMap(map, finds, page.bundesland)
            }
        }
        if (page.entries.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                Text(
                    "Noch keine Kennzeichen eingeklebt.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                )
            }
        }
        items(page.entries, key = { it.kuerzel }, contentType = { "slot" }) { entry ->
            Slot(entry, field = !recent) { onSelect(entry.kuerzel) }
        }
    }
}

/** Dashed field in the album, left out without [field]; a found plate lies on top, a little crooked. */
@Composable
private fun Slot(entry: AlbumEntry, field: Boolean, onClick: () -> Unit) {
    val found = entry.fund != null
    val outline = MaterialTheme.colorScheme.outline
    val night = LocalDayNight.current.night
    Box(
        Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clearAndSetSemantics { contentDescription = entry.kuerzel + if (found) ", gefunden" else ", fehlt" }
                .drawBehind {
                    if (!field) return@drawBehind
                    // at night a field lies a little deeper than the page
                    if (night) drawRoundRect(Color.Black.copy(alpha = 0.14f), cornerRadius = CornerRadius(4.dp.toPx()))
                    drawRoundRect(
                        outline,
                        cornerRadius = CornerRadius(4.dp.toPx()),
                        style = Stroke(
                            1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
                        )
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            if (found) {
                Sticker(entry.kuerzel)
            } else {
                Text(entry.kuerzel, style = MaterialTheme.typography.titleLarge, color = outline, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Sticker(code: String) {
    // pseudo random, but the same for a code every time
    val mix = remember(code) { code.hashCode() * -1640531535 }
    BoxWithConstraints(
        Modifier.fillMaxWidth().graphicsLayer {
            rotationZ = ((mix ushr 8) % 81) / 10f - 4f
            translationX = (((mix ushr 16) % 5) - 2).dp.toPx()
            translationY = (((mix ushr 24) % 5) - 2).dp.toPx()
        },
        contentAlignment = Alignment.Center
    ) {
        val seals = code.length <= 2
        val height = fitPlateHeight(code, maxWidth - 6.dp, 50.dp, seals)
        // at night the plate is dimmed only slightly, so that it does not glare but stays white
        val night = LocalDayNight.current.night
        PlateFrame(
            height = height,
            modifier = Modifier
                .padding(horizontal = 3.dp)
                .fillMaxWidth()
                .drawBehind {
                    // soft shadow in the shape of the plate, built from a few layers
                    val corner = size.height * 0.11f
                    repeat(4) { i ->
                        val grow = i * 0.9f.dp.toPx()
                        drawRoundRect(
                            Color.Black.copy(alpha = if (night) 0.16f else 0.08f),
                            Offset(1.dp.toPx() - grow, 2.5f.dp.toPx() - grow),
                            Size(size.width + 2 * grow, size.height + 2 * grow),
                            CornerRadius(corner + grow)
                        )
                    }
                },
            seals = seals,
            shade = if (night) 0.14f else 0f
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(code, maxLines = 1, softWrap = false, style = plateTextStyle(height))
            }
        }
    }
}

/** Asks before a find is struck from the album, because its points are lost with it. */
@Composable
private fun RemoveDialog(entry: AlbumEntry, fund: AlbumFund, onCancel: () -> Unit, onConfirm: () -> Unit) {
    // no line break between the number and the word
    val points = if (entry.punkte == 1) "1\u00A0Punkt" else "${entry.punkte}\u00A0Punkte"
    // a deleted player has no points left to lose
    val loss = if (fund.playerColor != null) " ${fund.playerName} verliert $points." else ""
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("${entry.kuerzel} entfernen?") },
        text = { Text("Das Kennzeichen wird aus dem Sammelalbum gestrichen.$loss") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Entfernen", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Abbrechen") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlateDialog(
    entry: AlbumEntry,
    onDismiss: () -> Unit,
    onWikipedia: (String) -> Unit,
    onRemove: () -> Unit
) {
    val fund = entry.fund
    val region = if (entry.bundesland == "bundesweit") "Bundesweit" else entry.bundesland
    val points = if (entry.punkte == 1) "1 Punkt" else "${entry.punkte} Punkte"
    Dialog(onDismissRequest = onDismiss) {
        // the same sign as outdoors, dimmed by night
        Outdoors {
            val tones = LocalSignTones.current
            val ink = if (fund != null) tones.onYellow else tones.onWhite
            Sign(
                color = if (fund != null) tones.yellow else tones.white,
                contentColor = ink,
                modifier = Modifier.padding(bottom = 6.dp).widthIn(max = 380.dp).fillMaxWidth()
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (fund != null) {
                        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val seals = entry.kuerzel.length <= 2
                            LicensePlate(
                                entry.kuerzel,
                                height = fitPlateHeight(entry.kuerzel, maxWidth, 72.dp, seals),
                                seals = seals
                            )
                        }
                        FittingText(entry.stadt, MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                        DialogText(region)
                        DialogText(points)
                        DialogText("${fund.playerName}, ${formatFoundAt(fund.timestamp)}")
                        entry.facts?.let { Facts(entry.kuerzel, it, ink) }
                    } else {
                        FittingText(entry.kuerzel, MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                        FittingText("Noch nicht gefunden", MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                        DialogText(points)
                        DialogText(region)
                    }
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        if (fund != null) DialogButton("Wikipedia", ink) { onWikipedia(entry.stadt) }
                        if (fund != null) DialogButton("Entfernen", ink, onRemove)
                        DialogButton("Schließen", ink, onDismiss)
                    }
                }
            }
        }
    }
}

/** How many vehicles carry the code, and size and inhabitants of the districts it belongs to. */
@Composable
private fun Facts(code: String, facts: CodeFacts, ink: Color) {
    val format = remember { NumberFormat.getIntegerInstance(Locale.GERMANY) }
    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(2.dp).background(ink))
    if (facts.vehicles != null) {
        val about = if (facts.estimated) "rund " else ""
        Fact(about + format.format(facts.vehicles), "Fahrzeuge mit $code", Modifier.fillMaxWidth())
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Fact(format.format(facts.inhabitants), "Einwohner", Modifier.weight(1f))
        Fact(format.format(facts.squareKilometres) + " km²", "Fläche", Modifier.weight(1f))
    }
    Text(facts.area.breakable(), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

@Composable
private fun Fact(value: String, name: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        FittingText(value, MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun DialogText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
}

@Composable
private fun DialogButton(text: String, color: Color, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.textButtonColors(contentColor = color)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
