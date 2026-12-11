@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.graphics.shapes.Morph
import sched.engine.Look

/**
 * The one screen frame (BLUEPRINT.md, The parts): the top bar, the timeline, the dock. What the top bar grows into ([overlay])
 * lies over the day, under the bar, so the day stays where it is. The dock [floats] over the foot of the day, as Material's
 * floating toolbar does, and what it grows into rises over the day from there; on a screen of its own the bottom has its own
 * room. While something is grown the timeline steps back, and `onBodyTap` makes a tap on it close what is open instead of acting.
 */
@Composable
fun Frame(
    top: @Composable () -> Unit,
    stepBack: Boolean,
    onBodyTap: (() -> Unit)?,
    /** What a screen reader calls the day while a tap on it closes what is open. */
    bodyTapLabel: String? = null,
    bottom: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    floats: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
    body: @Composable BoxScope.() -> Unit,
) {
    val fade by animateFloatAsState(if (stepBack) FADED else 1f, Motion.effects(), label = "stepBack")
    // With a floating dock only the dock rides the keyboard, frame by frame; the day keeps its place instead of squashing.
    val insets = if (floats) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime)) else Modifier.safeDrawingPadding()
    Column(modifier.fillMaxSize().background(Ink.ground).then(insets)) {
        // The top bar draws its shadow over the timeline's edge when it grows, so it comes first in z, not only in order.
        Box(Modifier.zIndex(1f)) { top() }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.fillMaxSize().fade { fade }, content = body)
            // Gesture: TAP_DAY_TO_CLOSE
            if (onBodyTap != null) Box(
                Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onBodyTap)
                    .semantics { if (bodyTapLabel != null) contentDescription = bodyTapLabel },
            )
            overlay()
            if (floats) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding(), horizontalAlignment = Alignment.CenterHorizontally, content = bottom)
        }
        if (!floats) Column(Modifier.fillMaxWidth().zIndex(1f), horizontalAlignment = Alignment.CenterHorizontally, content = bottom)
    }
}

/** The to-do button: the count of things with no time now, warm only while something from earlier waits for a decision. */
data class ToDoButton(val count: Int, val warm: Boolean, val label: String, val onClick: () -> Unit)

/**
 * The top bar (SCREENS.md, Top bar): where you are and what is waiting. The day in view with its chevron, one status line,
 * Today when away from now, the to-do button and settings. It never carries a message. While [open], it takes the overlay tone
 * and its panel ([TopPanel]) continues it below, over the day. The day's title and status slide the way the day changed
 * ([day] orders them); a new minute changes the status in place.
 */
@Composable
fun TopBar(
    title: String, status: String?, day: Long, titleAction: String, onTitle: () -> Unit,
    today: String?, onToday: () -> Unit,
    todo: ToDoButton?,
    settingsLabel: String, dot: Boolean, onSettings: () -> Unit,
    open: Boolean, monthOpen: Boolean,
) {
    val tone by animateColorAsState(if (open) Ink.overlay else Ink.ground, Motion.effects(), label = "topTone")
    Surface(Modifier.fillMaxWidth(), color = tone) {
        Row(Modifier.fillMaxWidth().padding(start = Space.S, end = Space.S, top = Space.S), verticalAlignment = Alignment.CenterVertically) {
                // A screen reader hears the day and its status, then what a tap does.
                Tap(onTitle, Modifier.weight(1f), base = Color.Transparent, label = listOfNotNull(title, status, titleAction).joinToString(". ")) {
                    Slide(Triple(day, title, status), order = { it.first }) { (_, t, st) ->
                        Column(Modifier.padding(horizontal = Space.S, vertical = Space.Xs)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Txt(t, Role.Title, lines = 1, heading = true)
                                ChevronIcon(if (monthOpen) Chevron.Up else Chevron.Down)
                            }
                            if (st != null) Txt(st, Role.Quiet, lines = 2)
                        }
                    }
                }
                Appear(today != null, sideways = true) { if (today != null) ActionButton(today, onToday, Tone.Tonal, Modifier.padding(horizontal = Space.Xxs)) }
                if (todo != null && todo.count > 0) {
                    val count = todo.count.toString()
                    ActionButton(
                        count, todo.onClick, if (todo.warm) Tone.Warm else Tone.Option, Modifier.padding(horizontal = Space.Xxs).pulseOn(count),
                        glyph = Glyph.LIST, spoken = todo.label,
                    )
                }
                if (dot) BadgedBox(badge = { Badge() }) { GlyphButton(settingsLabel, Glyph.TUNE, onSettings) }
                else GlyphButton(settingsLabel, Glyph.TUNE, onSettings)
        }
    }
}

/**
 * What the top bar grows into (the month, the to-do list), lying over the day under the bar: the overlay tone continued from
 * the bar, square against it, round below, with its shadow. It grows out of what was pressed and folds back into it; its handle
 * drags it back up. A long one scrolls inside its room.
 */
@Composable
fun BoxScope.TopPanel(open: Boolean, label: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
        Appear(open, fromTop = true, grow = true) {
            // Its handle at the foot drags it back up, as a sheet's drags it down.
            val drag = rememberDragClose(Edge.TOP, onClose)
            Surface(Modifier.fillMaxWidth().container(Edge.TOP, label).then(drag.follows), shape = Corners.panel, color = Ink.overlay, shadowElevation = Lift.Grown.shadow) {
                Column {
                    Column(
                        // Gesture: SCROLL
                        Modifier.fillMaxWidth().heightIn(max = Measure.PanelMax).verticalScroll(rememberScrollState())
                            .padding(start = Space.L, end = Space.L, top = Space.S),
                        verticalArrangement = Arrangement.spacedBy(Space.S), content = content,
                    )
                    Box(Modifier.fillMaxWidth().then(drag.handle), contentAlignment = Alignment.Center) { BottomSheetDefaults.DragHandle() }
                }
            }
        }
    }

/**
 * A short screen of its own (the permission screen): its content as one centred group, so the space around it is balanced
 * rather than left over below, and its action at the foot. It scrolls if the text is very large.
 */
@Composable
fun CentredScreen(bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Frame(top = {}, stepBack = false, onBodyTap = null, bottom = bottom, modifier = Modifier.container(Edge.WHOLE, null)) {
        Column(
            // Gesture: SCROLL
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.L),
            verticalArrangement = Arrangement.spacedBy(Space.L, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally, content = content,
        )
    }

/** The one large shape at the head of a short screen: Material's cookie, in the soft accent, with its icon. */
@Composable
fun Hero(glyph: Glyph) {
    val cookie = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    Box(Modifier.size(Measure.Hero).clip(MorphShape(cookie, 1f)).background(Ink.accentSoft), contentAlignment = Alignment.Center) {
        GlyphIcon(glyph, Ink.onAccentSoft, size = Measure.Touch)
    }
}

/**
 * A screen of its own (settings), in the same frame: Material's large top bar, which collapses as the content
 * scrolls, with a back arrow when there is somewhere to go back to, and the same bottom. `content` gets the modifier to put on
 * whatever scrolls.
 */
@Composable
fun LayerScreen(title: String, back: String?, onBack: () -> Unit, bottom: @Composable ColumnScope.() -> Unit = {}, content: @Composable (Modifier) -> Unit) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Frame(
        top = {
            LargeFlexibleTopAppBar(
                title = { Text(title, modifier = Modifier.semantics { heading() }) },
                navigationIcon = { if (back != null) GlyphButton(back, Glyph.CHEVRON_BACK, onBack) },
                windowInsets = WindowInsets(0.dp),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ink.ground, scrolledContainerColor = Ink.ground),
                scrollBehavior = behavior,
            )
        },
        stepBack = false, onBodyTap = null, bottom = bottom, modifier = Modifier.container(Edge.WHOLE, title).nestedScroll(behavior.nestedScrollConnection),
    ) { content(Modifier.fillMaxSize()) }
}
