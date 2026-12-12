package sched.app.kit

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.max
import sched.engine.Look

/**
 * Where one block sits: its start and length in minutes from midnight, and its lane of `lanes` beside what overlaps it. [id]
 * is the same block across changes (its time, its title), so a change moves it rather than drawing a new one.
 */
data class Placed(val key: Any, val start: Int, val minutes: Int, val lane: Int, val lanes: Int, val id: Any = key)

/**
 * One day's hours, drawn to scale (1.5 dp a minute): a quiet label per hour and no grid lines, the blocks, and on today the
 * now-line. A tap on empty time gives its minute, to the quarter hour; a screen reader gets the same as an action, since it
 * cannot aim at a time. An empty day needs no line of its own: the status line already says so.
 * It scrolls itself: to `focus` (a minute) when that changes, back to the top when `home` changes, and it tells `onAway`
 * whether it is scrolled away from the top.
 */
@Composable
fun TimelineSurface(
    fromHour: Int, hourLabel: (Int) -> String, now: Int?, opensAt: Int, sleep: List<IntRange>,
    focus: Int?, home: Int, onAway: (Boolean) -> Unit,
    emptyAction: String, onEmpty: (Int) -> Unit,
    items: List<Placed>, ending: @Composable () -> Unit, shown: (Placed) -> Boolean = { true }, block: @Composable (Placed) -> Unit,
) {
    // Every day runs to midnight.
    val toHour = 24
    val scroll = rememberScrollState()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val hour = Measure.Hour
    val hourPx = with(density) { hour.toPx() }
    val base = fromHour * 60
    // Room above the first hour, so its label and a now-line at the very start never touch the header.
    val top = Space.M
    val topPx = with(density) { top.toPx() }
    fun y(minute: Int): Dp = top + hour * (minute - base) / 60f
    fun px(minute: Int) = ((minute - base) * hourPx / 60).toInt().coerceAtLeast(0)
    val spec = rememberGlide()
    // A screen's height is one step.
    suspend fun glideTo(target: Int) = glide(scroll.value, target, scroll.viewportSize, { scroll.scrollTo(it) }) { scroll.animateScrollTo(it, spec) }
    // It opens where the day starts for the person (waking, or now), not at midnight; a block in focus wins.
    LaunchedEffect(Unit) { if (focus == null) scroll.scrollTo(px(opensAt)) }
    LaunchedEffect(focus) { if (focus != null) glideTo(px(focus - LEAD_MINUTES)) }
    LaunchedEffect(home) { if (home > 0) glideTo(0) }
    // Scrolling changes the position every frame; only crossing the line is news, so only that recomposes.
    val away by remember(hourPx) { derivedStateOf { scroll.value > hourPx * AWAY_HOURS } }
    LaunchedEffect(away) { onAway(away) }
    // Gesture: SCROLL
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(top + hour * (toHour - fromHour) + Space.Xl)
                // Gesture: TAP_EMPTY
                .pointerInput(fromHour) {
                    detectTapGestures { p -> Origin.source = null; Origin.becoming = null; onEmpty(((base + (p.y - topPx).coerceAtLeast(0f) / hourPx * 60).toInt() / 15 * 15).coerceIn(0, 24 * 60 - 15)) }
                }
                .semantics { customActions = listOf(CustomAccessibilityAction(emptyAction) { Origin.source = null; Origin.becoming = null; onEmpty(now?.let { (it + 14) / 15 * 15 } ?: base); true }) },
        ) {
            // The hour column fits its widest label at the phone's text size: never cut off, never wider than needed.
            val style = Role.Small.style
            val labels = (fromHour until toHour).map(hourLabel)
            val widest = remember(labels, style, density) { labels.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0 }
            val gutter = max(Measure.Gutter, Space.L + with(density) { widest.toDp() } + Space.S)
            val area = maxWidth - gutter - Space.L
            // Sleep hours: a quiet band behind everything, the whole width, so the night reads as night and stays reachable.
            for (b in sleep) Box(Modifier.offset(y = y(b.first)).fillMaxWidth().height(hour * (b.last + 1 - b.first) / 60f).background(Ink.band))
            for (h in fromHour until toHour) {
                Txt(labels[h - fromHour], Role.Small, Modifier.offset(y = y(h * 60)).width(gutter).padding(start = Space.L, end = Space.S), lines = 1)
            }
            // Midnight closes the day: its label, the same as the hour it is.
            Txt(hourLabel(0), Role.Small, Modifier.offset(y = y(toHour * 60)).width(gutter).padding(start = Space.L, end = Space.S), lines = 1)
            // The now-line runs behind the blocks: it never strikes through a title, and a block happening now shows the time
            // by its own fill. Its dot sits in front, at the edge of the hour column, so now is always findable.
            if (now != null) Box(Modifier.offset(x = gutter, y = y(now) - Measure.NowLine / 2).width(area - Space.Xs).height(Measure.NowLine).background(Ink.accent))
            // Change shows as movement (Motion: [Changing]): a block whose time changed slides there and its neighbours make room,
            // a new one grows in where it lands, one that went (finished, deleted, undone) folds away where it was.
            Changing(items, { it.id }, shown = shown, around = { p, block ->
                val w = area / p.lanes
                val box = with(density) { listOf((gutter + w * p.lane).toPx(), y(p.start).toPx(), (w - Space.Xs).toPx(), max(hour * p.minutes / 60f, Measure.BlockMin).toPx()) }
                Box(Modifier.movesTo(box[0], box[1], box[2], box[3])) { block() }
            }) { p, _, _ -> block(p) }
            if (now != null) {
                val dot = Measure.NowDot
                Box(Modifier.offset(x = gutter - dot / 2, y = y(now) - dot / 2).size(dot).background(Ink.accent, CircleShape))
            }
        }
        // The next day at the foot: a day has its end, and the next is one tap away.
        Box(Modifier.padding(start = Space.L, end = Space.L, bottom = Space.Xl)) { ending() }
        // The dock floats over the foot of the day: the last hour can still be scrolled clear of it.
        Spacer(Modifier.height(Measure.MicLarge + Space.Xl * 2))
    }
}

/** A block focused on is shown with this much of the day above it. */
private const val LEAD_MINUTES = 30
/** Scrolled further than this from the top, the way back is offered. */
private const val AWAY_HOURS = 2

/** What sets a block apart beyond its state: the next thing, and the one happening now. */
enum class Emphasis { None, Next, Running }

/**
 * One item on the timeline; its height is its length. Its state is a [Look] like everything else's; the next thing is tinted
 * and larger, and one happening now fills in the tonal colour down to now, as it goes. With [onFinish], holding it finishes it.
 *
 * Content decides what to drop (BLUEPRINT.md, The parts), never cutting a word while something less important can go: the mark goes
 * first when the title would not fit beside it, then the time; the title wraps to a second line before the time is given up
 * for height, and its size steps down before a line of it is cut. Only a title too long for two lines is cut. A block never
 * counts down: the status line is the one place that says how long.
 */
@Composable
fun Block(
    look: Look, emphasis: Emphasis, glyph: Glyph?, title: String, time: String, progress: Float?, onClick: () -> Unit,
    onFinish: (() -> Unit)? = null, finishLabel: String? = null, becomes: Any? = null,
) {
    countRebuild("block:$title")
    val next = emphasis == Emphasis.Next
    val measurer = rememberTextMeasurer()
    val quietStyle = Role.Quiet.style
    // The title's size steps down before a line of it is cut: a short block at a large text size still shows its whole title.
    // The next thing is the one in large type; one happening now shows itself by its fill and the now-line at its edge.
    val sizes = listOf(if (emphasis == Emphasis.Next) Role.Next else Role.Item, Role.Item, Role.Body, Role.Quiet).distinct().map { it to it.style }
    val density = LocalDensity.current
    val iconPx = with(density) { (Measure.IconSmall + Space.S).roundToPx() }
    val gapPx = with(density) { Space.Xxs.roundToPx() }
    Tap(
        onClick, Modifier.fillMaxSize(), look, base = if (next) Ink.accentSoft else Ink.group, baseContent = if (next) Ink.onAccentSoft else Ink.main,
        label = "$title, $time", onHold = onFinish, holdLabel = finishLabel, becomes = becomes,
    ) {
        Box {
            if (progress != null) Box(Modifier.fillMaxWidth().fillMaxHeight(progress.coerceIn(0f, 1f)).background(Ink.tonal))
            BoxWithConstraints(Modifier.padding(horizontal = Space.M, vertical = Space.S)) {
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                // What fits is decided once for this title, time, size and text scale, and remembered: a block redrawn with the
                // same content (a new minute, a page coming back) measures nothing.
                val fit = remember(title, time, w, h, sizes, quietStyle, glyph != null, iconPx, gapPx) {
                    fun oneLine(text: String, style: androidx.compose.ui.text.TextStyle, width: Int) =
                        !measurer.measure(text, style, maxLines = 1, softWrap = false, constraints = Constraints(maxWidth = width.coerceAtLeast(0))).didOverflowWidth
                    val (role, titleStyle) = sizes.firstOrNull { measurer.measure(title, it.second, maxLines = 1).size.height <= h } ?: sizes.last()
                    val titleLine = measurer.measure(title, titleStyle, maxLines = 1).size.height
                    val quietLine = measurer.measure(time, quietStyle, maxLines = 1).size.height
                    // Width: the mark only when the title still fits on one line beside it.
                    val mark = glyph != null && oneLine(title, titleStyle, w - iconPx)
                    val titleWidth = if (mark) w - iconPx else w
                    // Height: the title's second line comes before the detail line.
                    val wraps = !oneLine(title, titleStyle, titleWidth)
                    val titleLines = if (wraps && h >= titleLine * 2) 2 else 1
                    val roomForDetail = h >= titleLine * titleLines + gapPx + quietLine
                    // The time goes whole or not at all.
                    Fit(role, titleLines, mark, time.takeIf { roomForDetail && oneLine(it, quietStyle, w) })
                }
                Column(verticalArrangement = Arrangement.spacedBy(Space.Xxs)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        if (fit.mark && glyph != null) GlyphIcon(glyph, size = Measure.IconSmall)
                        Txt(title, fit.role, ink = Color.Unspecified, lines = fit.lines)
                    }
                    if (fit.detail != null) Txt(fit.detail, Role.Quiet, ink = Color.Unspecified, lines = 1)
                }
            }
        }
    }
}


/** What a block shows, decided from its room: the title's size and lines, whether the mark fits, and the time if it fits whole. */
private data class Fit(val role: Role, val lines: Int, val mark: Boolean, val detail: String?)
