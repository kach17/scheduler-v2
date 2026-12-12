@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import sched.engine.Look

/*
 * The states and reactions every element shares (DESIGN.md, States). A state is the engine's [Look]; how it looks
 * is decided here, once, so a selected block, a selected day and a selected choice are the same thing to the eye.
 */


/** The container of a thing in this state; `base` is its resting colour. */
@Composable
fun Look.container(base: Color): Color = when (this) {
    Look.SELECTED -> Ink.accent
    Look.NEEDS_YOU -> Ink.warm
    else -> base
}

/** Its content colour; `base` is the resting one. */
@Composable
fun Look.content(base: Color): Color = when (this) {
    Look.SELECTED -> Ink.onAccent
    Look.NEEDS_YOU -> Ink.onWarm
    else -> base
}

/** What a row's value is drawn in: the accent once it has changed. */
@Composable
fun Look.valueInk(): Color = when (this) {
    Look.CHANGED -> Ink.accent
    Look.SELECTED -> Ink.onAccent
    Look.NEEDS_YOU -> Ink.onWarm
    else -> Ink.quiet
}

/** Past, done, outside the month, unavailable: one fade. */
val Look.fade: Float get() = if (this == Look.STEPPED_BACK || this == Look.UNAVAILABLE) FADED else 1f


/**
 * The one fill (BLUEPRINT: touches), drawn the one way: from the start edge, [part] of the width (0 to 1), in [ink] at the fill's
 * strength. A hold filling and the time left to undo are the same thing to the eye.
 */
fun DrawScope.drawFill(ink: Color, part: Float) {
    if (part > 0f) drawRect(ink.copy(alpha = FILL), size = size.copy(width = size.width * part.coerceAtMost(1f)))
}

private const val FILL = 0.16f

/** How long "just happened" shows: the one pulse, then the thing is at rest again. */
const val JUST_HAPPENED_MS = 2_000L

/**
 * Busy, inside the thing that was touched (BLUEPRINT: empty and busy): its [content] until the work has taken [BUSY_AFTER_MS],
 * then Material's loading indicator in its place, so a quick result never flashes it. The one place busy is shown.
 */
@Composable
fun BusyOr(busy: Boolean, color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(busy) { slow = false; if (busy) { delay(BUSY_AFTER_MS); slow = true } }
    Swap(busy && slow) { shown -> if (shown) LoadingIndicator(modifier.size(Measure.Icon + Space.S), color = color) else content() }
}

private const val BUSY_AFTER_MS = 300L

/** The one line shown where there is nothing. */
@Composable
fun Empty(text: String, modifier: Modifier = Modifier) = Txt(text, Role.Quiet, modifier)

/** Which way the one chevron points: on to something, opens below, closes up. */
enum class Chevron(val turn: Float) { Forward(0f), Down(90f), Up(270f) }

/** The chevron turns to its new way rather than flipping: opening and closing are the same motion, both ways. */
@Composable
fun ChevronIcon(way: Chevron) {
    val turn by rememberTurn(way.turn, "chevron")
    GlyphIcon(Glyph.CHEVRON, Ink.quiet, turn = { turn })
}

/**
 * BLUEPRINT: performance. Counts how often a part is rebuilt, by name, when a test provides the counts; in the app there are
 * none and it does nothing. The rebuild test uses it to show that a change redraws only what it changed.
 */
val LocalRebuilds = staticCompositionLocalOf<MutableMap<String, Int>?> { null }

/**
 * [value], or while it is gone, the last it was: something closing is still drawn as it last was (a form turning back into its
 * item). Kept only once a frame is applied, never while composing (BLUEPRINT: lifetimes).
 */
@Composable
fun <T : Any> rememberLatest(value: T?): T? {
    val kept = remember { arrayOfNulls<Any>(1) }
    SideEffect { if (value != null) kept[0] = value }
    @Suppress("UNCHECKED_CAST")
    return value ?: kept[0] as T?
}

@Composable
fun countRebuild(name: String) {
    val counts = LocalRebuilds.current ?: return
    SideEffect { counts[name] = (counts[name] ?: 0) + 1 }
}
