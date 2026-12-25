package com.c1131g.reminder

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.random.Random

private val reelRow = 40.dp
internal val ReelHeight = reelRow * 3
private const val SPIN_MS = 2200
private const val TICK_GAP_MS = 45L

/** Fast at first, then a long slow finish, like a wheel running down. */
private val runDown = CubicBezierEasing(0.1f, 0.7f, 0.12f, 1f)

/**
 * The titles that roll past before [landing]: other titles in random order, repeated when there are
 * few, never the same one twice in a row, and the winner last.
 */
internal fun reelTitles(titles: List<String>, landing: String, random: Random, length: Int = 26): List<String> {
    val others = titles.filter { it != landing }.distinct()
    if (others.isEmpty()) return listOf(landing)
    val reel = mutableListOf<String>()
    while (reel.size < length - 1) {
        val round = others.shuffled(random)
        reel += if (others.size > 1 && round.first() == reel.lastOrNull()) round.drop(1) + round.first() else round
    }
    return reel.take(length - 1) + landing
}

/** A drum of [titles] that spins once and stops on the last one, ticking as each title passes. */
@Composable
internal fun SpinReel(titles: List<String>, onLanded: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val landed by rememberUpdatedState(onLanded)
    val place = remember(titles) { Animatable(0f) }
    LaunchedEffect(titles) {
        place.animateTo(titles.lastIndex.toFloat(), tween(SPIN_MS, easing = runDown))
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        landed()
    }
    LaunchedEffect(titles) {
        var last = 0L
        snapshotFlow { place.value.roundToInt() }.collect { index ->
            // The first titles pass too fast to feel one by one.
            val now = SystemClock.uptimeMillis()
            if (index > 0 && now - last >= TICK_GAP_MS) {
                last = now
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        }
    }
    val first by remember(titles) { derivedStateOf { floor(place.value).toInt() - 1 } }
    Box(Modifier.fillMaxWidth().height(ReelHeight).clipToBounds().clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(reelRow).clip(RoundedCornerShape(14.dp)).background(Crem.colors.accent.copy(alpha = 0.14f)))
        for (index in first..first + 3) {
            val title = titles.getOrNull(index) ?: continue
            Text(
                title,
                style = CremType.title3,
                color = Crem.colors.label,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).graphicsLayer {
                    // Titles away from the middle turn back and fade, as on the side of a drum.
                    val away = index - place.value
                    translationY = away * reelRow.toPx()
                    rotationX = (away * -38f).coerceIn(-80f, 80f)
                    val near = 1f - 0.16f * abs(away)
                    scaleX = near
                    scaleY = near
                    alpha = (1f - 0.55f * abs(away)).coerceIn(0f, 1f)
                },
            )
        }
    }
}
