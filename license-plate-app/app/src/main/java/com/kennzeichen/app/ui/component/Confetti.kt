package com.kennzeichen.app.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import com.kennzeichen.app.ui.PlayerColors
import com.kennzeichen.app.ui.theme.SignColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private class Particle(random: Random) {
    val angle = random.nextDouble(-PI, 0.0)
    val speed = 0.35f + random.nextFloat() * 0.75f
    val size = 0.012f + random.nextFloat() * 0.014f
    val spin = random.nextFloat() * 1400f - 700f
    val color = (PlayerColors + SignColors.Yellow).random(random)
    val delay = random.nextFloat() * 0.12f
}

/** One burst of confetti from the upper middle that falls out of the picture. */
@Composable
fun Confetti(count: Int, modifier: Modifier = Modifier) {
    val particles = remember(count) { Random(count).let { r -> List(count) { Particle(r) } } }
    val progress = remember(count) { Animatable(0f) }
    LaunchedEffect(count) { progress.animateTo(1f, tween(3800, easing = LinearEasing)) }
    Canvas(modifier) {
        val now = progress.value
        if (now >= 1f) return@Canvas
        val unit = size.width
        particles.forEach { p ->
            val t = (now - p.delay) / (1f - p.delay)
            if (t <= 0f) return@forEach
            val seconds = t * 3f
            val drag = 1f - 1f / (1f + 2.2f * seconds)
            val x = size.width / 2 + (cos(p.angle) * p.speed * unit * drag).toFloat()
            val y = size.height * 0.3f + (sin(p.angle) * p.speed * unit * drag).toFloat() + unit * 0.24f * seconds * seconds
            val side = p.size * unit
            rotate(p.spin * t, Offset(x, y)) {
                drawRect(
                    color = p.color.copy(alpha = (1f - t).coerceIn(0f, 0.25f) * 4f),
                    topLeft = Offset(x - side / 2, y - side),
                    size = Size(side, side * 2)
                )
            }
        }
    }
}
