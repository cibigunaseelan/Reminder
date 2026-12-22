@file:Suppress("ktlint:standard:function-naming")

package com.c1131g.reminder

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.roundToInt

private const val RETREAT_TRAVEL = 60f

/** Makes the tab bar step back while you read down a page and return as soon as you scroll up. */
@Stable
class BarRetreat {
    var small by mutableStateOf(false)
    private var travelled = 0f

    val watcher =
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // A change of direction starts counting again; pulling at the top always brings it back.
                if (consumed.y * travelled < 0f) travelled = 0f
                travelled += consumed.y
                if (travelled < -RETREAT_TRAVEL) small = true
                if (travelled > RETREAT_TRAVEL || available.y > 0f) small = false
                return Offset.Zero
            }
        }
}

/** A [BarRetreat] that starts full size again on every [page]. */
@Composable
fun rememberBarRetreat(page: Any?): BarRetreat {
    val retreat = remember { BarRetreat() }
    LaunchedEffect(page) { retreat.small = false }
    return retreat
}

/**
 * The floating glass tab bar shared by all four apps. The lens flows to the chosen tab like a drop
 * of liquid; hold and slide along the bar to move it by hand. When [small] the names tuck away.
 */
@Composable
fun GlassTabBar(
    titles: List<String>,
    icons: List<ImageVector>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val dark = isSystemInDarkTheme()
    val open by animateFloatAsState(if (small) 0f else 1f, glide(), label = "barSize")
    // The tab under a sliding finger; the page follows when it lifts.
    var held by remember { mutableStateOf<Int?>(null) }
    val select by rememberUpdatedState(onSelect)
    val lit = held ?: selected
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Surface(
            modifier =
                Modifier
                    .widthIn(min = 48.dp * titles.size + 10.dp)
                    .fillMaxWidth(0.72f + 0.28f * open)
                    .shadow(18.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.18f))
                    .border(0.5.dp, Color.White.copy(alpha = if (dark) 0.12f else 0.7f), CircleShape),
            shape = CircleShape,
            color = Crem.colors.cell.copy(alpha = if (dark) 0.86f else 0.9f),
        ) {
            BoxWithConstraints(
                Modifier
                    .padding(5.dp)
                    .height(lerp(48.dp, 58.dp, open))
                    .pointerInput(titles.size) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                held?.let(select)
                                held = null
                            },
                            onDragCancel = { held = null },
                        ) { change, _ ->
                            val over = (change.position.x / size.width * titles.size).toInt().coerceIn(titles.indices)
                            if (over != held) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            held = over
                        }
                    },
            ) {
                // A page opened over the tabs, such as Settings, has no tab to mark.
                if (lit in titles.indices) {
                    val (start, end) = liquidEdges(lit, maxWidth / titles.size)
                    Box(
                        Modifier
                            .offset(x = start)
                            .width(end - start)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    )
                }
                Row(Modifier.fillMaxSize()) {
                    titles.forEachIndexed { index, title ->
                        TabItem(
                            title,
                            icons[index],
                            lit = index == lit,
                            selected = index == selected,
                            open = open,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (index != selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(index)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabItem(
    title: String,
    icon: ImageVector,
    lit: Boolean,
    selected: Boolean,
    /** 1 with the name showing, 0 with it tucked away. */
    open: Float,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(if (lit) MaterialTheme.colorScheme.primary else Crem.colors.secondaryLabel, glide(), label = "tabTint")
    // The icon hops as the lens reaches it.
    val hop = remember { Animatable(0f) }
    val was = remember { booleanArrayOf(lit) }
    LaunchedEffect(lit) {
        val arrived = lit && !was[0]
        was[0] = lit
        if (arrived) hop.animateTo(1f, spring(stiffness = Spring.StiffnessMedium))
        hop.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow))
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            modifier
                .fillMaxHeight()
                .selectable(selected = selected, role = Role.Tab, interactionSource = null, indication = null, onClick = onClick),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier =
                Modifier.size(24.dp).graphicsLayer {
                    translationY = -3.dp.toPx() * hop.value
                    scaleX = 1f + 0.14f * hop.value
                    scaleY = 1f + 0.14f * hop.value
                },
        )
        // The name keeps its place in the tree when tucked away, so it is still read out.
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            modifier =
                Modifier
                    .layout { measurable, constraints ->
                        val name = measurable.measure(constraints)
                        layout(name.width, (name.height * open).roundToInt()) { name.place(0, 0) }
                    }.graphicsLayer { alpha = open * open },
        )
    }
}

/** Fades the page out under the floating bar, so words never run through it. */
@Composable
fun BottomEdge(modifier: Modifier = Modifier) {
    val page = Crem.colors.groupedBackground
    Box(
        modifier
            .fillMaxWidth()
            .height(116.dp)
            .background(
                Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.36f to page.copy(alpha = 0.88f), 1f to page.copy(alpha = 0.97f)),
            ),
    )
}
