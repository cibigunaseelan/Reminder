@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.c1131g.reminder

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// The motion kit shared by Cmon, Cnot, Crou and Crem. Every effect here answers something the
// person did, can be interrupted, and ends at once when the system turns animations off.

/** Settles without overshoot, from wherever the value is now. */
internal fun <T> glide() = spring<T>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)

/** A small overshoot, kept for icons landing and rewards. */
private fun <T> land() = spring<T>(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)

// ---- A page arriving ----

private const val ARRIVAL_WINDOW_MS = 500L
private const val ARRIVAL_STEP_MS = 40
private const val ARRIVAL_LAST = 7

/** Hands out turns to the groups of one page while it opens. Anything shown later is simply there. */
class Arrival {
    private val opened = SystemClock.uptimeMillis()
    private var turn = 0

    fun turn(): Int? = if (SystemClock.uptimeMillis() - opened > ARRIVAL_WINDOW_MS) null else minOf(turn++, ARRIVAL_LAST)
}

private val LocalArrival = staticCompositionLocalOf<Arrival?> { null }

/** Lets the groups inside [content] rise into place one after another, once, as the page opens. */
@Composable
fun Arriving(content: @Composable () -> Unit) {
    val arrival = remember { Arrival() }
    CompositionLocalProvider(LocalArrival provides arrival, content = content)
}

/** Takes this block's turn in the page's arrival. Scrolling back to it doesn't replay it. */
@Composable
fun Modifier.arrive(): Modifier {
    val arrival = LocalArrival.current ?: return this
    val turn = remember { arrival.turn() } ?: return this
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        shown.animateTo(1f, tween(380, delayMillis = turn * ARRIVAL_STEP_MS, easing = LinearOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = shown.value
        translationY = (1f - shown.value) * 20.dp.toPx()
    }
}

/** An icon that lands: it grows in with a slight turn and one soft overshoot. */
@Composable
fun Modifier.landing(): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, land()) }
    return graphicsLayer {
        val size = 0.5f + 0.5f * shown.value
        scaleX = size
        scaleY = size
        rotationZ = (1f - shown.value) * -14f
        alpha = shown.value.coerceIn(0f, 1f)
    }
}

// ---- Navigation bar ----

/**
 * The bar above a scrolling page. Its buttons stay put; the page's name fades in once the large
 * title has [scrolled] away, with a hairline under it.
 */
@Composable
fun NavBar(
    title: String,
    scrolled: Boolean,
    leading: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    val shown by animateFloatAsState(if (scrolled) 1f else 0f, glide(), label = "navTitle")
    val line = Crem.colors.separator
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .drawBehind {
                drawLine(line.copy(alpha = shown), Offset(0f, size.height), Offset(size.width, size.height), 0.5.dp.toPx())
            },
        contentAlignment = Alignment.Center,
    ) {
        // The large title is already read out, so this copy is decoration.
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .padding(horizontal = 104.dp)
                    .graphicsLayer {
                        alpha = shown
                        translationY = (1f - shown) * 8.dp.toPx()
                    }.clearAndSetSemantics {},
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            leading()
            Spacer(Modifier.weight(1f))
            actions()
        }
    }
}

// ---- Sheets that leave the way they came ----

private val LocalLeaving = compositionLocalOf<(() -> Unit)?> { null }

/** True once the sheet being shown is on its way out, so its buttons stop acting. */
val sheetLeaving: Boolean
    @Composable get() = LocalLeaving.current != null

/**
 * Shows a sheet while [value] is set. When it is cleared the sheet stays just long enough to slide
 * away, so saving and closing look the same as pulling it down.
 */
@Composable
fun <T : Any> Leaving(
    value: T?,
    content: @Composable (T) -> Unit,
) {
    var kept by remember { mutableStateOf(value) }
    val opening = remember { intArrayOf(0, 0) }
    val gone = remember { { kept = null } }
    // Opening again while the last one is leaving starts a new sheet with fresh fields.
    if (value != null && opening[1] == 0) opening[0]++
    opening[1] = if (value != null) 1 else 0
    if (value != null && kept != value) kept = value
    val shown = value ?: kept ?: return
    key(opening[0]) {
        CompositionLocalProvider(LocalLeaving provides if (value == null) gone else null) { content(shown) }
    }
}

/** [Leaving] for a sheet that is simply open or not. */
@Composable
fun WhileOpen(
    open: Boolean,
    content: @Composable () -> Unit,
) = Leaving(Unit.takeIf { open }) { content() }

/** Every bottom sheet. Its groups rise in as it opens; [linger] holds it a moment to show a result. */
@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    full: Boolean = true,
    linger: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = full)
    val leave = LocalLeaving.current
    LaunchedEffect(leave) {
        if (leave == null) return@LaunchedEffect
        try {
            if (linger) Animatable(0f).animateTo(1f, tween(320))
            state.hide()
        } finally {
            leave()
        }
    }
    val colors = Crem.colors.raised()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = colors.groupedBackground) {
        CompositionLocalProvider(LocalLeaving provides null, LocalCremColors provides colors) { Arriving { content() } }
    }
}

/**
 * The scrolling part of a sheet. What sits above it stays put, so Close and Save are always in reach,
 * and a hairline fades in once the form slides under them.
 */
@Composable
fun ColumnScope.SheetBody(
    gap: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val line = Crem.colors.separator
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .drawWithContent {
                drawContent()
                val shown = (scroll.value / 24.dp.toPx()).coerceIn(0f, 1f)
                drawRect(line, size = Size(size.width, 0.5.dp.toPx()), alpha = shown)
            }.verticalScroll(scroll)
            .padding(start = 20.dp, end = 20.dp, top = gap),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/** A question asked from the bottom of the screen: an icon, what will happen, then the choices. */
@Composable
fun AskSheet(
    icon: ImageVector,
    title: String,
    text: String,
    onDismiss: () -> Unit,
    tint: Color = Crem.colors.red,
    choices: @Composable ColumnScope.() -> Unit,
) {
    AppSheet(onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconTile(icon, tint, 64.dp, Modifier.landing())
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Crem.colors.secondaryLabel, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = choices)
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        }
    }
}

/** A soft round tile behind an icon. */
@Composable
fun IconTile(
    icon: ImageVector,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.48f))
    }
}

/** What a list says when it has nothing in it yet. */
@Composable
fun EmptyState(
    icon: ImageVector,
    text: String,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(icon, MaterialTheme.colorScheme.primary, 56.dp, Modifier.landing())
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Crem.colors.secondaryLabel, textAlign = TextAlign.Center)
    }
}

// ---- Values that change ----

/**
 * A number whose digits roll one by one, up when it grows and down when it shrinks. The last digit
 * moves first. Screen readers get the final value only.
 */
@Composable
fun RollingText(
    value: String,
    up: Boolean,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
) {
    // Digits of one width, so nothing beside them shifts as they turn.
    val even = style.copy(fontFeatureSettings = "tnum")
    FlowRow(modifier.clearAndSetSemantics { text = AnnotatedString(value) }) {
        value.forEachIndexed { index, digit ->
            // Counted from the end, so a longer number keeps its digits in their own columns.
            val place = value.length - index
            key(place) {
                val pace = (620f - place * 45f).coerceAtLeast(220f)
                AnimatedContent(
                    targetState = digit,
                    transitionSpec = {
                        (
                            slideInVertically(spring(0.86f, pace)) { if (up) it else -it } + fadeIn(spring(1f, pace))
                        ).togetherWith(
                            slideOutVertically(spring(0.86f, pace)) { if (up) -it else it } + fadeOut(spring(1f, pace)),
                        ).using(SizeTransform(clip = true))
                    },
                    label = "digit",
                ) { Text(it.toString(), style = even, color = color, fontWeight = fontWeight) }
            }
        }
    }
}

/** A rounded bar that fills from empty when it first appears, then follows [fraction]. */
@Composable
fun GrowBar(
    fraction: Float,
    color: Color = MaterialTheme.colorScheme.primary,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val filled = remember { Animatable(0f) }
    LaunchedEffect(fraction) { filled.animateTo(fraction.coerceIn(0f, 1f), spring(1f, Spring.StiffnessLow)) }
    val shown by animateColorAsState(color, glide(), label = "barColor")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(Crem.colors.fill)) {
        Box(Modifier.fillMaxWidth(filled.value.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(shown))
    }
}

/** Text that a line is drawn through, start to end, when it is [struck]; the line runs back when it isn't. */
@Composable
fun StrikeText(
    text: String,
    struck: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val drawn by animateFloatAsState(if (struck) 1f else 0f, glide(), label = "strike")
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val line =
        Modifier.drawWithContent {
            drawContent()
            val lines = layout ?: return@drawWithContent
            var left = drawn * (0 until lines.lineCount).sumOf { (lines.getLineRight(it) - lines.getLineLeft(it)).toDouble() }.toFloat()
            for (index in 0 until lines.lineCount) {
                if (left <= 0f) break
                val start = lines.getLineLeft(index)
                val width = minOf(left, lines.getLineRight(index) - start)
                val y = (lines.getLineTop(index) + lines.getLineBottom(index)) / 2f
                drawLine(color, Offset(start, y), Offset(start + width, y), 1.5.dp.toPx())
                left -= width
            }
        }
    Text(text, style = style, color = color, onTextLayout = { layout = it }, modifier = modifier.then(line))
}

/** A ring that opens out from a control as it turns on: the reward for finishing something. */
@Composable
fun Modifier.burst(
    active: Boolean,
    color: Color,
    key: Any? = null,
): Modifier {
    val ring = remember(key) { Animatable(1f) }
    val before = remember(key) { booleanArrayOf(active) }
    LaunchedEffect(active, key) {
        val turnedOn = active && !before[0]
        before[0] = active
        if (turnedOn) {
            ring.snapTo(0f)
            ring.animateTo(1f, tween(460, easing = LinearOutSlowInEasing))
        } else {
            ring.snapTo(1f)
        }
    }
    return drawBehind {
        val spread = ring.value
        if (spread < 1f) {
            drawCircle(
                color.copy(alpha = (1f - spread) * 0.7f),
                radius = size.minDimension / 2 * (0.5f + 0.5f * spread),
                style = Stroke((1f - spread) * 4.dp.toPx() + 0.5f),
            )
        }
    }
}

/**
 * The two edges of a marker over equal slots. The edge facing the way it moves goes first and the
 * other catches up, so it stretches like a drop of liquid.
 */
@Composable
fun liquidEdges(
    index: Int,
    slot: Dp,
): Pair<Dp, Dp> {
    val last = remember { intArrayOf(index, 1) }
    if (index != last[0]) {
        last[1] = if (index > last[0]) 1 else 0
        last[0] = index
    }
    val forward = last[1] == 1
    val first = spring<Dp>(dampingRatio = 0.84f, stiffness = 700f)
    val second = spring<Dp>(dampingRatio = 0.84f, stiffness = 260f)
    val start by animateDpAsState(slot * index, if (forward) second else first, label = "edgeStart")
    val end by animateDpAsState(slot * (index + 1), if (forward) first else second, label = "edgeEnd")
    return start to maxOf(end, start)
}
