package com.c1131g.reminder

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** What letting go past the mark does, and how it looks behind the row. */
class SwipeAction(
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val onAct: () -> Unit,
)

private val swipeMark = 84.dp

/**
 * A row that can be pulled aside: right for [right], left for [left]. The row sticks to the finger,
 * ticks once at the point where letting go acts, and always springs back. The same actions must
 * also have buttons, since a swipe can't be found by a screen reader.
 */
@Composable
fun SwipeRow(
    background: Color,
    right: SwipeAction?,
    left: SwipeAction?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val mark = with(LocalDensity.current) { swipeMark.toPx() }
    val pulled = remember { Animatable(0f) }
    val armed by remember(mark) { derivedStateOf { abs(pulled.value) >= mark } }
    val showing by remember(right, left) {
        derivedStateOf {
            when {
                pulled.value > 0.5f -> right
                pulled.value < -0.5f -> left
                else -> null
            }
        }
    }
    val drag =
        rememberDraggableState { delta ->
            val before = pulled.value
            // Past the mark the row gets heavier, so it never feels like it could leave.
            val weight = if (abs(before) > mark) 0.35f else 1f
            val next = (before + delta * weight).coerceIn(if (left == null) 0f else -mark * 1.8f, if (right == null) 0f else mark * 1.8f)
            if (abs(before) < mark && abs(next) >= mark) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            scope.launch { pulled.snapTo(next) }
        }
    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .draggable(
                state = drag,
                orientation = Orientation.Horizontal,
                enabled = right != null || left != null,
                onDragStopped = {
                    if (armed) showing?.onAct?.invoke()
                    scope.launch { pulled.animateTo(0f, spring(0.82f, 380f)) }
                },
            ),
    ) {
        showing?.let { action ->
            val pop by animateFloatAsState(if (armed) 1.15f else 0.8f, spring(0.5f, 600f), label = "swipeIcon")
            Row(
                Modifier
                    .matchParentSize()
                    .background(action.tint)
                    .padding(horizontal = 20.dp)
                    .clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(8.dp, if (action === right) Alignment.Start else Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    action.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier =
                        Modifier.size(22.dp).graphicsLayer {
                            scaleX = pop
                            scaleY = pop
                        },
                )
                Text(action.label, style = CremType.footnote, color = Color.White, maxLines = 1)
            }
        }
        Box(Modifier.offset { IntOffset(pulled.value.roundToInt(), 0) }.background(background)) { content() }
    }
}
