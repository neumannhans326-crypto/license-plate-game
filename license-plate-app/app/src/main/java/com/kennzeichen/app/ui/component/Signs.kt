package com.kennzeichen.app.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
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

/** Two galvanised steel posts behind the signs, down to the grass. */
private fun Modifier.posts(night: Boolean) = drawWithCache {
    val width = 13.dp.toPx()
    val shade = if (night) 0.55f else 0f
    val steel = listOf(0xFF6F7679, 0xFFC9CED0, 0xFFA5ABAE, 0xFF5D6366).map { lerp(Color(it), Color.Black, shade) }
    val xs = listOf(size.width * 0.2f, size.width * 0.8f - width)
    val brushes = xs.map { Brush.horizontalGradient(0f to steel[0], 0.3f to steel[1], 0.6f to steel[2], 1f to steel[3], startX = it, endX = it + width) }
    val top = 30.dp.toPx()
    val random = Random(9)
    val dark = if (night) Color(0xFF0E160B) else Color(0xFF3F5426)
    val light = if (night) Color(0xFF2B3A20) else Color(0xFF8AA04B)
    val tufts = List(26) {
        val start = Offset((random.nextFloat() * 1.8f - 0.4f) * width, size.height + random.nextFloat() * 5.dp.toPx())
        val length = (12f + random.nextFloat() * 18f).dp.toPx()
        Triple(start, start + Offset((random.nextFloat() - 0.5f) * length * 0.8f, -length), lerp(dark, light, random.nextFloat()))
    }
    onDrawBehind {
        xs.forEachIndexed { i, x ->
            drawRect(brushes[i], Offset(x, top), Size(width, size.height - top))
            // grass around the foot
            tufts.forEach { (start, tip, color) ->
                drawLine(color, start + Offset(x, 0f), tip + Offset(x, 0f), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

/**
 * Screen by the roadside: landscape, sun or moon in the corner and a scrolling column of signs on two
 * posts. Children are centered; give gaps of 14.dp or more so that the posts stay visible.
 */
@Composable
fun Roadside(content: @Composable ColumnScope.() -> Unit) {
    val night = LocalDayNight.current.night
    StatusBarIcons(dark = !night)
    Box(Modifier.fillMaxSize()) {
        // own layer: stays still while the signs scroll
        Box(Modifier.fillMaxSize().landscape())
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val signsHeight = maxHeight - 64.dp - 26.dp
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SunMoonButton(Modifier.align(Alignment.End).heightIn(max = 64.dp))
                Column(
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 26.dp)
                        .heightIn(min = signsHeight)
                        .posts(night)
                        .padding(bottom = 60.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content
                )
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
