package com.kennzeichen.app.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kennzeichen.app.ui.theme.LocalDayNight
import com.kennzeichen.app.ui.theme.SignColors
import com.kennzeichen.app.ui.theme.StatusBarIcons
import kotlin.math.hypot
import kotlin.random.Random

enum class SignShape { BOARD, ARROW }

/** Corners of a sign, moved inwards by [inset]; clockwise from the top left. */
private fun corners(shape: SignShape, size: Size, inset: Float): List<Offset> {
    val right = size.width - inset
    val bottom = size.height - inset
    if (shape == SignShape.BOARD) {
        return listOf(Offset(inset, inset), Offset(right, inset), Offset(right, bottom), Offset(inset, bottom))
    }
    val shoulder = size.width - size.height * 0.5f - inset * 0.4f
    return listOf(
        Offset(inset, inset), Offset(shoulder, inset), Offset(size.width - inset * 1.4f, size.height / 2),
        Offset(shoulder, bottom), Offset(inset, bottom)
    )
}

private fun roundedPath(points: List<Offset>, radius: Float) = Path().apply {
    points.forEachIndexed { i, corner ->
        val before = points[(i + points.size - 1) % points.size]
        val after = points[(i + 1) % points.size]
        fun towards(other: Offset): Offset {
            val d = other - corner
            return corner + d * (radius / hypot(d.x, d.y)).coerceAtMost(0.5f)
        }
        val start = towards(before)
        val end = towards(after)
        if (i == 0) moveTo(start.x, start.y) else lineTo(start.x, start.y)
        quadraticBezierTo(corner.x, corner.y, end.x, end.y)
    }
    close()
}

/**
 * Sheet metal sign: shadow, bare aluminium edge, slightly uneven light on the reflective film and the
 * printed border line. At night it is lit by headlights from the front. Shapes are built once per size.
 */
private fun Modifier.signFace(shape: SignShape, face: Color, line: Color, night: Boolean) = drawWithCache {
    val radius = if (shape == SignShape.BOARD) 11.dp.toPx() else 5.dp.toPx()
    fun outline(inset: Dp) = roundedPath(corners(shape, size, inset.toPx()), (radius - inset.toPx() * 0.6f).coerceAtLeast(1f))
    val edge = outline(0.dp)
    val film = outline(1.5.dp)
    val border = outline(6.dp)
    val metal = if (night) Color(0xFF6E7375) else Color(0xFFC3C8CA)
    val light = if (night) {
        Brush.radialGradient(
            listOf(lerp(face, Color.White, 0.08f), face, lerp(face, Color.Black, 0.38f)),
            Offset(size.width * 0.5f, size.height * 0.55f),
            maxOf(size.width, size.height) * 0.72f
        )
    } else {
        Brush.linearGradient(
            0f to lerp(face, Color.White, 0.09f), 0.45f to face, 1f to lerp(face, Color.Black, 0.1f),
            start = Offset.Zero, end = Offset(size.width, size.height)
        )
    }
    val stroke = Stroke(2.5.dp.toPx())
    onDrawBehind {
        translate(1.5.dp.toPx(), 5.dp.toPx()) { drawPath(edge, Color.Black.copy(alpha = 0.13f)) }
        translate(0.8.dp.toPx(), 2.5.dp.toPx()) { drawPath(edge, Color.Black.copy(alpha = 0.22f)) }
        drawPath(edge, metal)
        drawPath(film, light)
        drawPath(border, line, style = stroke)
    }
}

/** A sign with any content. Text inside uses [contentColor] by default. Keep about 18.dp padding to the border line. */
@Composable
fun Sign(
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    shape: SignShape = SignShape.BOARD,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val night = LocalDayNight.current.night
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Box(
            modifier
                .signFace(shape, color, contentColor, night)
                .then(if (onClick != null) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier)
        ) { content() }
    }
}

/** Direction sign that is used as a button. */
@Composable
fun ArrowSign(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = SignColors.Yellow,
    contentColor: Color = SignColors.Black,
    enabled: Boolean = true
) {
    Sign(
        // a disabled sign is bleached, not see-through
        color = if (enabled) color else lerp(color, Color(0xFFC9CBC8), 0.75f),
        contentColor = if (enabled) contentColor else Color(0xFF8A8D8B),
        modifier = modifier.widthIn(max = 330.dp).fillMaxWidth(),
        shape = SignShape.ARROW,
        onClick = onClick,
        enabled = enabled
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 64.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                text,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(start = 22.dp, end = 40.dp, top = 10.dp, bottom = 10.dp)
            )
        }
    }
}

/** Round sign with a red ring, like a speed limit. Shows the points of a find. */
@Composable
fun LimitSign(number: String, diameter: Dp, modifier: Modifier = Modifier) {
    val night = LocalDayNight.current.night
    Box(
        modifier.size(diameter).drawWithCache {
            val r = size.minDimension / 2
            val face = if (night) {
                Brush.radialGradient(listOf(Color.White, Color(0xFFCBC8BC)), radius = r)
            } else {
                Brush.linearGradient(listOf(Color.White, SignColors.White, Color(0xFFDEDCD4)))
            }
            val ring = Brush.linearGradient(listOf(lerp(SignColors.Red, Color.White, 0.14f), SignColors.Red, lerp(SignColors.Red, Color.Black, 0.18f)))
            onDrawBehind {
                drawCircle(Color.Black.copy(alpha = 0.13f), r, center + Offset(1.5.dp.toPx(), 5.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.22f), r, center + Offset(0.8.dp.toPx(), 2.5.dp.toPx()))
                drawCircle(if (night) Color(0xFF6E7375) else Color(0xFFC3C8CA), r)
                drawCircle(face, r - 1.5.dp.toPx())
                drawCircle(ring, r * 0.86f, style = Stroke(r * 0.2f))
            }
        },
        contentAlignment = Alignment.Center
    ) {
        val fontSize = with(LocalDensity.current) { (diameter * if (number.length > 2) 0.4f else 0.52f).toSp() }
        Text(
            number,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = fontSize, lineHeight = fontSize),
            color = SignColors.Black,
            maxLines = 1
        )
    }
}

/** Small colored field with a number, like a road number. Stands for one player. */
@Composable
fun PlayerBadge(color: Color, text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(34.dp)
            .drawWithCache {
                val outer = roundedPath(corners(SignShape.BOARD, size, 0f), 6.dp.toPx())
                val inner = roundedPath(corners(SignShape.BOARD, size, 2.dp.toPx()), 5.dp.toPx())
                onDrawBehind {
                    drawPath(outer, SignColors.White)
                    drawPath(inner, color)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val fontSize = with(LocalDensity.current) { 21.dp.toSp() }
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize, lineHeight = fontSize), color = SignColors.Black)
    }
}

/** Where a sign hangs: its lower edge and whether it is wide enough to cover the posts. */
private data class Hanging(val bottom: Float, val coversPosts: Boolean)

private val PostWidth = 19.dp
private val PostTop = 13.dp

/**
 * Two galvanised tubes with plastic caps that stick out above the first sign. Signs throw a shadow on
 * them, and the grass around the foot is drawn once into a small bitmap.
 */
private fun Modifier.posts(night: Boolean, signs: () -> List<Hanging>) = drawWithCache {
    val width = PostWidth.toPx()
    val shade = if (night) 0.5f else 0f
    fun steel(color: Long) = lerp(Color(color), Color.Black, shade)
    val xs = listOf(size.width * 0.2f - width / 2, size.width * 0.8f - width / 2)
    // sun from the upper right: core shadow on the left, highlight right of the middle, soft reflection at the edges
    val tubes = xs.map {
        Brush.horizontalGradient(
            0f to steel(0xFF7C8385), 0.1f to steel(0xFF62696C), 0.3f to steel(0xFF858C8F), 0.58f to steel(0xFFC4C9CA),
            0.68f to steel(0xFFDDE0E0), 0.8f to steel(0xFFB3B9BB), 1f to steel(0xFF858C8E),
            startX = it, endX = it + width
        )
    }
    val bottom = size.height
    val random = Random(3)
    // fine scratches along the zinc coating
    val scratches = List(46) {
        Triple(random.nextFloat(), random.nextFloat(), if (random.nextBoolean()) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f))
    }
    val cap = Size(width * 1.12f, 6.dp.toPx())
    val capBrushes = xs.map {
        Brush.horizontalGradient(listOf(Color(0xFF17191A), steel(0xFF55595B), Color(0xFF242728)), it, it + width)
    }

    val foot = Size(96.dp.toPx(), 58.dp.toPx())
    val grass = ImageBitmap(foot.width.toInt(), foot.height.toInt())
    CanvasDrawScope().draw(this, layoutDirection, Canvas(grass), foot) {
        val colors = GrassColors(night)
        val ground = foot.height * 0.8f
        // trodden earth and the shadow of the post, away from the sun
        val center = Offset(foot.width * 0.45f, ground)
        val radius = foot.width * 0.44f
        scale(1f, 0.24f, center) {
            drawCircle(
                Brush.radialGradient(listOf(colors.shadow.copy(alpha = 0.85f), colors.shadow.copy(alpha = 0.4f), Color.Transparent), center, radius),
                radius, center
            )
        }
    }
    val tufts = ImageBitmap(foot.width.toInt(), foot.height.toInt())
    CanvasDrawScope().draw(this, layoutDirection, Canvas(tufts), foot) {
        val colors = GrassColors(night)
        val ground = foot.height * 0.84f
        repeat(64) { i ->
            val t = i / 64f
            val side = random.nextFloat() * 2f - 1f
            val length = (13f + 17f * random.nextFloat() * (1.1f - side * side)).dp.toPx()
            blade(
                Offset(foot.width / 2 + side * foot.width * 0.3f, ground + t * foot.height * 0.15f * (1f - side * side) - side * side * foot.height * 0.05f), length,
                length * (side * 0.3f + (random.nextFloat() - 0.4f) * 0.4f), (1.5f + random.nextFloat() * 1.6f).dp.toPx(),
                lerp(colors.shadow, colors.pick(random), 0.6f + 0.4f * t)
            )
        }
    }

    onDrawBehind {
        xs.forEachIndexed { i, x ->
            val corner = Offset(x + width / 2 - foot.width / 2, bottom - foot.height * 0.8f)
            drawImage(grass, corner)
            drawRect(tubes[i], Offset(x, cap.height * 0.6f), Size(width, bottom - cap.height * 0.6f))
            clipRect(x, cap.height, x + width, bottom) {
                scratches.forEach { (sx, sy, color) ->
                    val from = Offset(x + sx * width, sy * bottom)
                    drawLine(color, from, from + Offset(0f, (12f + sx * 34f).dp.toPx()), 0.8.dp.toPx())
                }
                signs().forEach { sign ->
                    if (sign.coversPosts) {
                        val length = 26.dp.toPx()
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.55f), 0.45f to Color.Black.copy(alpha = 0.3f), 1f to Color.Transparent,
                                startY = sign.bottom, endY = sign.bottom + length
                            ),
                            Offset(x, sign.bottom), Size(width, length)
                        )
                    }
                }
                // darker towards the grass
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0x73202A14)), bottom - 70.dp.toPx(), bottom),
                    Offset(x, bottom - 70.dp.toPx()), Size(width, 70.dp.toPx())
                )
            }
            drawRoundRect(capBrushes[i], Offset(x - (cap.width - width) / 2, 0f), cap, CornerRadius(cap.height * 0.45f))
            drawImage(tufts, corner)
        }
    }
}

/** Centered column of signs on their posts, down to the grass. */
@Composable
private fun SignColumn(night: Boolean, minHeight: Dp, content: @Composable () -> Unit) {
    var hanging by remember { mutableStateOf(emptyList<Hanging>()) }
    Layout(content, Modifier.fillMaxWidth().posts(night) { hanging }) { measurables, constraints ->
        val gap = 16.dp.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val signs = mutableListOf<Hanging>()
        val tops = mutableListOf<Int>()
        var y = PostTop.roundToPx()
        placeables.forEach {
            tops += y
            y += it.height
            signs += Hanging(y.toFloat(), it.width > constraints.maxWidth * 0.7f)
            y += gap
        }
        if (hanging != signs) hanging = signs
        layout(constraints.maxWidth, maxOf(minHeight.roundToPx(), y + 60.dp.roundToPx())) {
            placeables.forEachIndexed { i, it -> it.placeRelative((constraints.maxWidth - it.width) / 2, tops[i]) }
        }
    }
}

/**
 * Screen by the roadside: landscape, sun or moon in the corner and a scrolling column of signs on two
 * posts. The signs are centered with a gap in which the posts show.
 */
@Composable
fun Roadside(content: @Composable () -> Unit) {
    val night = LocalDayNight.current.night
    StatusBarIcons(dark = !night)
    Box(Modifier.fillMaxSize()) {
        // own layer: stays still while the signs scroll
        Box(Modifier.fillMaxSize().landscape())
        if (!night) DriftingClouds(Modifier.fillMaxSize())
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val signsHeight = maxHeight - 64.dp - 34.dp
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SunMoonButton(Modifier.align(Alignment.End).heightIn(max = 64.dp))
                Box(Modifier.widthIn(max = 480.dp).padding(horizontal = 14.dp).padding(bottom = 34.dp)) {
                    SignColumn(night, signsHeight, content)
                }
            }
        }
    }
}

/** White additional sign with a short text. */
@Composable
fun InfoSign(text: String, modifier: Modifier = Modifier) {
    Sign(SignColors.White, SignColors.Black, modifier) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        )
    }
}
