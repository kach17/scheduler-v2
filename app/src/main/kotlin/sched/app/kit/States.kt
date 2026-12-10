package sched.app.kit

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import sched.engine.Look

/*
 * The states and reactions every element shares (DESIGN.md, States and Behaviour). A state is the engine's [Look]; how it looks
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

/** Selected things are rounder. */
@Composable
fun Look.shape(base: Shape): Shape = if (this == Look.SELECTED) MaterialTheme.shapes.extraLarge else base

/**
 * Everything tappable that is not a button: a row, a pill, a block, a day, the date. One press (the shape tightens while held,
 * the ripple, a light haptic), one way each state looks, colours that settle instead of snapping, and one short pulse when it
 * has just changed. An unavailable thing still answers a tap, to say why.
 */
@Composable
fun Tap(
    onClick: () -> Unit, modifier: Modifier = Modifier, look: Look = Look.REST, base: Color = Ink.group, baseContent: Color = Ink.main,
    shape: Shape = MaterialTheme.shapes.large, label: String? = null, content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val container by animateColorAsState(look.container(base), label = "container")
    val ink by animateColorAsState(look.content(baseContent), label = "content")
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(look) { if (look == Look.JUST_HAPPENED) { pulse.animateTo(PULSE); pulse.animateTo(1f) } }
    Surface(
        onClick = { haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onClick() },
        modifier = modifier.graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }.alpha(look.fade)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        shape = if (pressed) MaterialTheme.shapes.small else look.shape(shape),
        color = container, contentColor = ink, interactionSource = source, content = content,
    )
}

/** How far a thing grows in its one pulse. */
private const val PULSE = 1.04f

/** Everything that comes and goes does it this one way: it fades and unfolds, and leaves the way it came. */
@Composable
fun Appear(visible: Boolean, content: @Composable () -> Unit) =
    AnimatedVisibility(visible, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { content() }

/** One thing in a place replaced by another (the dock by a sheet, one sheet by the next), with the same motion. */
@Composable
fun <T> Swap(target: T, key: (T) -> Any? = { it }, content: @Composable (T) -> Unit) =
    AnimatedContent(target, contentKey = key, transitionSpec = { (fadeIn() + expandVertically()) togetherWith (fadeOut() + shrinkVertically()) }, label = "swap") {
        content(it)
    }

/** The one line shown where there is nothing. */
@Composable
fun Empty(text: String, modifier: Modifier = Modifier) = Txt(text, Role.Quiet, modifier)

/** Which way the one chevron points: on to something, opens below, closes up. */
enum class Chevron(val turn: Float) { Forward(0f), Down(90f), Up(270f) }

@Composable
fun ChevronIcon(way: Chevron) = GlyphIcon(Glyph.CHEVRON, Ink.quiet, turn = way.turn)
