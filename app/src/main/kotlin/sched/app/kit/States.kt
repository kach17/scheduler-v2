@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
 * The one fill (BLUEPRINT: touches): how strongly it tints whatever it fills, whether a hold, a block happening
 * now, or the time left to undo.
 */
const val FILL = 0.16f


/** Busy: Material's loading indicator, inside the thing that was touched. */
@Composable
fun Busy(color: Color, modifier: Modifier = Modifier) = LoadingIndicator(modifier.size(Measure.Icon + Space.S), color = color)

/** The one line shown where there is nothing. */
@Composable
fun Empty(text: String, modifier: Modifier = Modifier) = Txt(text, Role.Quiet, modifier)

/** Which way the one chevron points: on to something, opens below, closes up. */
enum class Chevron(val turn: Float) { Forward(0f), Down(90f), Up(270f) }

/** The chevron turns to its new way rather than flipping: opening and closing are the same motion, both ways. */
@Composable
fun ChevronIcon(way: Chevron) {
    val turn by animateFloatAsState(way.turn, Motion.fastSpatial(), label = "chevron")
    GlyphIcon(Glyph.CHEVRON, Ink.quiet, turn = { turn })
}
