@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import sched.engine.Look

/**
 * The one screen frame (DESIGN.md, Kit): the top, the body, and the bottom area, in one column. The body takes what is left,
 * so whatever the bottom area holds (dock, notice, chip, a sheet) pushes it up and never covers it. While something else has
 * the focus the body dims, and `onBodyTap` makes a tap on it close that thing instead of acting. Every screen uses this frame.
 */
@Composable
fun Frame(
    top: @Composable () -> Unit,
    dimmed: Boolean,
    onBodyTap: (() -> Unit)?,
    bottom: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
    body: @Composable BoxScope.() -> Unit,
) {
    val fade by animateFloatAsState(if (dimmed) DIMMED else 1f, label = "dim")
    Column(modifier.fillMaxSize().background(Ink.ground).safeDrawingPadding()) {
        top()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.fillMaxSize().alpha(fade), content = body)
            // While something is open over the body, a tap on it closes that and does nothing else (the zones table's rule).
            if (onBodyTap != null) Box(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onBodyTap))
            // What drops from the top bar lies over the dimmed body, against the bar.
            overlay()
        }
        // The bottom area: one surface at a time (the dock or a sheet in its place), with the chip and the notice above it.
        Column(
            Modifier.fillMaxWidth().animateContentSize(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.S), content = bottom,
        )
    }
}

/**
 * The top of the day: the day in view with a chevron (it opens the month), one status line under it, and the one button at
 * the end, with a dot while something needs setting up. Never carries messages.
 */
@Composable
fun TopBar(
    title: String, status: String?, titleAction: String, onTitle: () -> Unit,
    actionLabel: String, actionGlyph: Glyph, dot: Boolean, onAction: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(start = Space.S, end = Space.S, top = Space.S), verticalAlignment = Alignment.CenterVertically) {
        Tap(onTitle, Modifier.weight(1f), base = Color.Transparent, label = titleAction) {
            Column(Modifier.padding(horizontal = Space.S, vertical = Space.Xs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Txt(title, Role.DayTitle, lines = 1, heading = true)
                    ChevronIcon(Chevron.Down)
                }
                if (status != null) Txt(status, Role.Quiet, lines = 1)
            }
        }
        if (dot) BadgedBox(badge = { Badge() }) { GlyphButton(actionLabel, actionGlyph, onAction) }
        else GlyphButton(actionLabel, actionGlyph, onAction)
    }
}

/**
 * A count with one tap target, in the row under the top bar: warm when something waits for the person, quiet otherwise. It
 * pulses when its count changes; it comes and goes with the one motion.
 */
@Composable
fun Pill(text: String, warm: Boolean, onClick: () -> Unit) =
    Tap(onClick, Modifier.heightIn(min = Measure.Touch).pulseOn(text), if (warm) Look.NEEDS_YOU else Look.REST, shape = Corners.press) {
        Box(Modifier.padding(horizontal = Space.L), contentAlignment = Alignment.Center) { Txt(text, Role.Label, ink = Color.Unspecified, lines = 1) }
    }

/**
 * A panel dropped from the top bar (the month, a list from a pill): it opens where it was tapped, against the bar, over the
 * dimmed day, in the one overlay tone with its shadow.
 */
@Composable
fun TopPanel(title: String?, content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth().semantics { paneTitle = title ?: "" }, shape = Corners.panel, color = Ink.overlay, shadowElevation = Measure.Lift) {
        Column(Modifier.padding(start = Space.L, end = Space.L, top = Space.S, bottom = Space.L), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            if (title != null) Txt(title, Role.Item, heading = true)
            content()
        }
    }

/** The row the pills sit in. It takes no room when it is empty. */
@Composable
fun PillRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().padding(horizontal = Space.L, vertical = Space.S), horizontalArrangement = Arrangement.spacedBy(Space.S), content = content)

/**
 * A screen of its own (settings, first run), in the same frame: Material's large top bar, which collapses as the content
 * scrolls, with a back arrow, and the same bottom area. `content` gets the modifier to put on whatever scrolls.
 */
@Composable
fun LayerScreen(title: String, back: String, onBack: () -> Unit, bottom: @Composable ColumnScope.() -> Unit = {}, content: @Composable (Modifier) -> Unit) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Frame(
        top = {
            LargeFlexibleTopAppBar(
                title = { Text(title, modifier = Modifier.semantics { heading() }) },
                navigationIcon = { GlyphButton(back, Glyph.CHEVRON_BACK, onBack) },
                windowInsets = WindowInsets(0.dp),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink.ground, scrolledContainerColor = Ink.ground),
                scrollBehavior = behavior,
            )
        },
        dimmed = false, onBodyTap = null, bottom = bottom, modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
    ) { content(Modifier.fillMaxSize()) }
}
