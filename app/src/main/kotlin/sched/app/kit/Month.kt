package sched.app.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import sched.engine.Look

/** One day in the month grid. What a cell shows is the caller's; how it looks is decided here. */
data class Cell(val number: String, val spoken: String, val inMonth: Boolean, val selected: Boolean, val today: Boolean, val past: Boolean, val dots: Int, val onClick: () -> Unit)

/**
 * The month, dropped down under the top bar over the timeline. Header: previous, the month, next, and Today when not on today.
 * Weekday letters sit on the same grid as the days. A sideways swipe turns the month, left is later; a tap outside it closes it.
 */
@Composable
fun MonthPanel(
    title: String, previous: String, next: String, onTurn: (Int) -> Unit, today: String?, onToday: () -> Unit,
    weekdays: List<String>, cells: List<Cell>, onOutside: () -> Unit,
) = Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onOutside)) {
    val turn by rememberUpdatedState(onTurn)
    var dragged by remember { mutableFloatStateOf(0f) }
    val swipe = with(LocalDensity.current) { Measure.Touch.toPx() }
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = Space.L).pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = { if (dragged < -swipe) turn(1) else if (dragged > swipe) turn(-1); dragged = 0f },
                onHorizontalDrag = { _, d -> dragged += d },
            )
        },
        shape = MaterialTheme.shapes.extraLarge, color = Ink.raised,
    ) {
        Column(Modifier.padding(Space.M)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphButton(previous, Glyph.CHEVRON_BACK, { turn(-1) })
                Txt(title, Role.Item, Modifier.weight(1f), align = TextAlign.Center, heading = true)
                GlyphButton(next, Glyph.CHEVRON, { turn(1) })
                if (today != null) ActionButton(today, onToday, Tone.Plain)
            }
            Row(Modifier.fillMaxWidth().padding(top = Space.S)) {
                weekdays.forEach { Txt(it, Role.Small, Modifier.weight(1f), align = TextAlign.Center, lines = 1) }
            }
            cells.chunked(7).forEach { week -> Row(Modifier.fillMaxWidth()) { week.forEach { DayCell(it, Modifier.weight(1f)) } } }
        }
    }
}

/**
 * One day: its number in a disc and up to three busy dots. Selected is the shared selected look; today is outlined; past days and
 * days of the next or last month step back with the one fade.
 */
@Composable
private fun DayCell(c: Cell, modifier: Modifier) {
    val look = if (c.selected) Look.SELECTED else if (!c.inMonth || c.past) Look.STEPPED_BACK else Look.REST
    Column(
        modifier.heightIn(min = Measure.Touch).alpha(look.fade).semantics(mergeDescendants = true) { contentDescription = c.spoken; selected = c.selected },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        val ring = if (c.today && !c.selected) Modifier.border(Measure.NowLine, Ink.accent, CircleShape) else Modifier
        Tap(c.onClick, Modifier.size(Measure.DayCell).then(ring), if (c.selected) Look.SELECTED else Look.REST, base = Color.Transparent, shape = CircleShape) {
            Box(contentAlignment = Alignment.Center) { Txt(c.number, Role.Body, ink = Color.Unspecified, lines = 1) }
        }
        Row(Modifier.padding(top = Space.Xxs), horizontalArrangement = Arrangement.spacedBy(Space.Xxs)) {
            repeat(3) { i -> Box(Modifier.size(Measure.Dot).background(if (i < c.dots) Ink.accent else Color.Transparent, CircleShape)) }
        }
    }
}
