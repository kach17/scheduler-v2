package sched.app.kit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * The sheet: one task at a time, in the dock's place (the form, a question, the keyboard) or above it (a list to read).
 * Every sheet closes the same three ways when it can be closed: dragging it down, Back, and its close button.
 */
@Composable
fun Sheet(
    title: String?, onClose: (() -> Unit)?, modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit,
) {
    if (onClose != null) BackHandler(onBack = onClose)
    var drag by remember { mutableFloatStateOf(0f) }
    val closeAt = with(LocalDensity.current) { Measure.Touch.toPx() * 2 }
    val dragging = if (onClose == null) Modifier else Modifier.draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { d -> drag = (drag + d).coerceAtLeast(0f) },
        onDragStopped = { if (drag > closeAt) onClose(); drag = 0f },
    )
    Surface(
        modifier.fillMaxWidth().heightIn(max = Measure.SheetMax).offset { IntOffset(0, drag.roundToInt()) }.then(dragging),
        shape = MaterialTheme.shapes.extraLarge, color = Ink.card, tonalElevation = Space.Xs,
    ) {
        Column(Modifier.padding(horizontal = Space.L, vertical = Space.S)) {
            if (onClose != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.padding(top = Space.Xs).size(Measure.Touch, Space.Xs).clip(CircleShape).background(Ink.line))
            }
            if (title != null || onClose != null) Header(title ?: "", Role.Heading, onClose = onClose, actions = actions)
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Space.S), content = content)
        }
    }
}

/** A full-screen layer over the title and timeline (the month, settings, first run): a header with its close, and Back. */
@Composable
fun Layer(title: String, onClose: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = Ink.background) {
        Column(Modifier.fillMaxSize().padding(horizontal = Space.L)) {
            Header(title, Role.Title, onClose = onClose, actions = actions)
            content()
        }
    }
}

/**
 * One item, everywhere it is drawn (a timeline block, a list line, a chip): its kind's icon (a tick when done), its time
 * and its title. `faded` marks past, done and skipped ones.
 */
@Composable
fun ItemLabel(glyph: Glyph, time: String?, title: String, faded: Boolean = false, modifier: Modifier = Modifier) =
    Row(modifier.alpha(if (faded) 0.55f else 1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        GlyphIcon(glyph, size = Measure.IconSmall)
        if (time != null) Txt(time, Role.Small, color = Ink.muted, lines = 1)
        Txt(title, Role.Small, lines = 1)
    }

/** An item in the timeline. `strong` marks the one just changed. */
@Composable
fun Block(strong: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Surface(
        modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium, color = Ink.block, contentColor = Ink.onBlock,
        border = if (strong) BorderStroke(Measure.NowLine, Ink.accent) else null,
    ) { Box(Modifier.padding(horizontal = Space.S, vertical = Space.Xs)) { content() } }
