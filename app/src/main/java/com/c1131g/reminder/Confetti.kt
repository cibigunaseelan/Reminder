package com.c1131g.reminder

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val PIECES = 56
private const val FALL_MS = 1500

private val confettiColors =
    listOf(Color(0xFF7D7AFF), Color(0xFF30D158), Color(0xFFFF9F0A), Color(0xFFFF6482), Color(0xFF64D2FF))

private class Piece(
    random: Random,
) {
    // Mostly upward, fanned out to both sides.
    private val angle = -PI / 2 + (random.nextDouble() - 0.5) * PI * 0.95
    private val speed = 170 + random.nextFloat() * 260
    val across = (cos(angle) * speed).toFloat()
    val up = (sin(angle) * speed).toFloat()
    val turn = (random.nextFloat() - 0.5f) * 1400
    val sway = random.nextFloat() * 6
    val width = 5 + random.nextFloat() * 4
    val color = confettiColors[random.nextInt(confettiColors.size)]
}

/**
 * Throws paper from the middle of this element each time [throws] goes up, over whatever is around
 * it. Nothing plays when the page first opens, or when the system turns animations off.
 */
@Composable
fun Modifier.confetti(throws: Int): Modifier {
    val time = remember { Animatable(1f) }
    val before = remember { intArrayOf(throws) }
    val pieces = remember(throws) { List(PIECES) { Piece(Random(throws * 1000 + it)) } }
    LaunchedEffect(throws) {
        val thrown = throws > before[0]
        before[0] = throws
        if (!thrown) return@LaunchedEffect
        time.snapTo(0f)
        time.animateTo(1f, tween(FALL_MS, easing = LinearEasing))
    }
    return zIndex(1f).drawWithContent {
        drawContent()
        val now = time.value
        if (now >= 1f) return@drawWithContent
        val seconds = now * FALL_MS / 1000
        val fade = ((1f - now) / 0.35f).coerceAtMost(1f)
        pieces.forEach { piece ->
            val x = center.x + (piece.across * seconds + sin(seconds * 5 + piece.sway) * 8).dp.toPx()
            val y = center.y + (piece.up * seconds + 330 * seconds * seconds).dp.toPx()
            // Paper turning over looks like its height opening and closing.
            val height = piece.width * 1.6f * (0.35f + 0.65f * kotlin.math.abs(cos(seconds * 7 + piece.sway)))
            val shape = Size(piece.width.dp.toPx(), height.dp.toPx())
            rotate(piece.turn * seconds, Offset(x, y)) {
                drawRect(piece.color, Offset(x - shape.width / 2, y - shape.height / 2), shape, alpha = fade)
            }
        }
    }
}
