package sched.app.kit

import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import sched.engine.Look

/** One day in the month grid. What a cell shows is the caller's; how it looks is decided here. */
data class Cell(val number: String, val spoken: String, val inMonth: Boolean, val selected: Boolean, val today: Boolean, val past: Boolean, val dots: Int, val onClick: () -> Unit)

/**
 * The month, grown from the title ([TopPanel]). Header: previous, the month, next, and Today (the same button as the top bar's)
 * whenever the month or the day in view is not today's. Weekday letters sit on the same grid as the days. A sideways swipe
 * turns the month, left is later, and the month slides the way it was turned ([Slide]): [month] orders it, [titleOf] and
 * [cellsOf] draw any month, so the one leaving keeps its own days while it goes. A tap on the day below closes it.
 */
@Composable
fun <M> MonthPanel(
    month: M, order: (M) -> Long, titleOf: (M) -> String, cellsOf: (M) -> List<Cell>,
    previous: String, next: String, onTurn: (Int) -> Unit, today: String?, onToday: () -> Unit, weekdays: List<String>,
) {
    val turn by rememberUpdatedState(onTurn)
    // Swiped by the one drag rule: the days follow a little, a tick at the point, and past it the month turns.
    val pull = rememberPull(Way.SIDEWAYS)
    // Gesture: SWIPE_MONTH
    Box(Modifier.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragEnd = { pull.release { turn(if (pull.offset.x < 0f) 1 else -1); pull.reset() } },
            onDragCancel = { pull.back() },
            onHorizontalDrag = { _, d -> pull.drag(Offset(d, 0f)) },
        )
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphButton(previous, Glyph.CHEVRON_BACK, { turn(-1) })
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Slide(month, order) { m -> Txt(titleOf(m), Role.Heading, align = TextAlign.Center, heading = true) }
                }
                GlyphButton(next, Glyph.CHEVRON, { turn(1) })
                Appear(today != null, sideways = true) { if (today != null) ActionButton(today, onToday, Tone.Tonal) }
            }
            Row(Modifier.fillMaxWidth()) {
                weekdays.forEach { Txt(it, Role.Small, Modifier.weight(1f), align = TextAlign.Center, lines = 1) }
            }
            Box(Modifier.offset { IntOffset((pull.offset.x * Feel.ELASTIC).roundToInt(), 0) }) {
                Slide(month, order) { m ->
                    Column { cellsOf(m).chunked(7).forEach { week -> Row(Modifier.fillMaxWidth()) { week.forEach { DayCell(it, Modifier.weight(1f)) } } } }
                }
            }
        }
    }
}

/**
 * One day: its number in a disc and up to three busy dots. Selected is the shared selected look; today has a tonal disc; past days and
 * days of the next or last month step back with the one fade.
 */
@Composable
private fun DayCell(c: Cell, modifier: Modifier) {
    val look = if (c.selected) Look.SELECTED else if (!c.inMonth || c.past) Look.STEPPED_BACK else Look.REST
    Column(
        modifier.heightIn(min = Measure.Touch).fade { look.fade }.semantics(mergeDescendants = true) { contentDescription = c.spoken; selected = c.selected },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        // Today is a filled disc, not a ring: shapes are told apart by their fill.
        val today = c.today && !c.selected
        Tap(
            c.onClick, Modifier.size(Measure.DayCell), if (c.selected) Look.SELECTED else Look.REST,
            base = if (today) Ink.tonal else Color.Transparent, baseContent = if (today) Ink.onTonal else Ink.main, shape = Corners.press,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Txt(c.number, Role.Body, ink = Color.Unspecified, lines = 1) }
        }
        Row(Modifier.padding(top = Space.Xxs), horizontalArrangement = Arrangement.spacedBy(Space.Xxs)) {
            repeat(3) { i -> Box(Modifier.size(Measure.Dot).background(if (i < c.dots) Ink.accent else Color.Transparent, CircleShape)) }
        }
    }
}
