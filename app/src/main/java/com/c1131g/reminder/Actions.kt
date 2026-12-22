@file:Suppress("ktlint:standard:function-naming")

package com.c1131g.reminder

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Buttons that show what they are about to do and then what they did.

private const val HOLD_MS = 900L

/** One button to a screen reader or a keyboard: activating it does the whole gesture. */
private fun Modifier.oneStep(
    label: String,
    enabled: Boolean,
    act: () -> Unit,
): Modifier =
    clearAndSetSemantics {
        role = Role.Button
        text = AnnotatedString(label)
        if (!enabled) disabled()
        onClick {
            if (enabled) act()
            enabled
        }
    }.onKeyEvent {
        val pressed = enabled && it.type == KeyEventType.KeyUp && (it.key == Key.Enter || it.key == Key.DirectionCenter)
        if (pressed) act()
        pressed
    }.focusable(enabled)

/**
 * Deletes only after being held: red fills the button while the finger is down and drains away if
 * it lifts early. The hold is timed on its own, so it is just as long with animations turned off.
 */
@Composable
fun HoldToDelete(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    text: String = "Hold to delete",
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val fill = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val delete by rememberUpdatedState(onDelete)
    val act = {
        if (!done) {
            done = true
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            delete()
        }
    }
    val press by animateFloatAsState(if (holding) 0.97f else 1f, glide(), label = "holdPress")
    val red = Crem.colors.red
    val filled = fill.value > 0.5f
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .scale(press)
            .clip(CircleShape)
            .background(if (enabled) red.copy(alpha = 0.14f) else Crem.colors.fill)
            .oneStep(text, enabled) { act() }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown()
                    holding = true
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    scope.launch { fill.animateTo(1f, tween(HOLD_MS.toInt(), easing = LinearEasing)) }
                    var held = true
                    withTimeoutOrNull(HOLD_MS) {
                        waitForUpOrCancellation()
                        held = false
                    }
                    if (held) {
                        act()
                        waitForUpOrCancellation()
                    } else if (!done) {
                        scope.launch { fill.animateTo(0f, glide()) }
                    }
                    holding = false
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxHeight().width(maxWidth * fill.value.coerceIn(0f, 1f)).background(red))
        val tint by animateColorAsState(
            when {
                !enabled -> Crem.colors.tertiaryLabel
                filled -> Color.White
                else -> red
            },
            glide(),
            label = "holdText",
        )
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(if (holding && !done) "Keep holding…" else text, style = MaterialTheme.typography.titleMedium, color = tint)
        }
    }
}

/** A button's label, which gives way to a tick and [doneText] once the work is [done]. */
@Composable
fun DoneLabel(
    text: String,
    done: Boolean,
    color: Color,
    doneText: String = "Saved",
) {
    AnimatedContent(
        targetState = done,
        transitionSpec = {
            (fadeIn(glide()) + scaleIn(spring(0.6f, Spring.StiffnessMedium), initialScale = 0.7f)).togetherWith(fadeOut(glide()))
        },
        contentAlignment = Alignment.Center,
        label = "doneLabel",
    ) { finished ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (finished) Icon(Icons.Rounded.Check, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            Text(if (finished) doneText else text, style = MaterialTheme.typography.labelLarge, color = color)
        }
    }
}
