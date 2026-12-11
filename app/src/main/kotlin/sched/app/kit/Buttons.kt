@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer

/**
 * How strongly a button speaks (DESIGN.md, The button). One Main per place; Tonal is there but never the focus (Cancel, Today,
 * a step); Option is a choice not taken; Warm needs you; Plain is words in the accent; Remove takes something away and is never
 * the primary. No button has an edge.
 */
enum class Tone { Main, Tonal, Option, Warm, Plain, Remove }

/** Two sizes: Regular in bars and rows, Large for a sheet's own buttons. */
enum class Heft { Regular, Large }

/**
 * Every labelled button, with every state in itself (DESIGN.md, The button). Pressed: its corners morph toward square, the
 * label settles a little smaller, and a haptic plays (firmer for the primary). Busy: the loading indicator takes the label's
 * place and the primary turns soft while it waits; it takes no second press. [fill]: progress or time left, as the one fill.
 * Refused: it shakes whenever [refused] changes. In a connected group it is [index] of [count]. [spoken] replaces the label
 * for a screen reader (a count, an icon).
 */
@Composable
fun ActionButton(
    label: String, onClick: () -> Unit, tone: Tone = Tone.Plain, modifier: Modifier = Modifier,
    heft: Heft = Heft.Regular, glyph: Glyph? = null, busy: Boolean = false, fill: (() -> Float)? = null, refused: Int = 0,
    spoken: String? = null, index: Int = 0, count: Int = 1, press: Press = rememberPress(),
) {
    val haptic = rememberHaptics()
    val waits = busy && tone == Tone.Main
    val container by animateColorAsState(if (waits) Ink.accentSoft else tone.container(), Motion.effects(), label = "button")
    val ink by animateColorAsState(if (waits) Ink.onAccentSoft else tone.ink(), Motion.effects(), label = "buttonInk")
    val pad = if (heft == Heft.Large) Space.Xl else Space.L
    Surface(
        onClick = { if (!busy) { haptic(if (tone == Tone.Main) Haptic.Commit else Haptic.Tick); onClick() } },
        modifier = modifier.marksOrigin().heightIn(min = if (heft == Heft.Large) Measure.ButtonLarge else Measure.Button).shake(refused)
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier),
        shape = Corners.button(press.pressed, index, count), color = container, contentColor = ink,
        interactionSource = press.source,
    ) {
        Box(
            Modifier.heightIn(min = if (heft == Heft.Large) Measure.ButtonLarge else Measure.Button).drawBehind {
                val f = fill?.invoke() ?: 0f
                if (f > 0f) drawRect(ink.copy(alpha = FILL), size = size.copy(width = size.width * f.coerceAtMost(1f)))
            },
            contentAlignment = Alignment.Center,
        ) {
            Swap(busy) { waiting ->
                if (waiting) Busy(ink, Modifier.padding(horizontal = pad))
                else Row(
                    Modifier.padding(horizontal = pad).settles(press),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.Xs),
                ) {
                    if (glyph != null) GlyphIcon(glyph, size = Measure.IconSmall)
                    Txt(label, if (heft == Heft.Large) Role.Action else Role.Label, ink = Color.Unspecified, lines = 1)
                }
            }
        }
    }
}

@Composable
private fun Tone.container(): Color = when (this) {
    Tone.Main -> Ink.accent
    Tone.Tonal -> Ink.tonal
    Tone.Option -> Ink.option
    Tone.Warm -> Ink.warm
    Tone.Plain, Tone.Remove -> Color.Transparent
}

@Composable
private fun Tone.ink(): Color = when (this) {
    Tone.Main -> Ink.onAccent
    Tone.Tonal -> Ink.onTonal
    Tone.Option -> Ink.main
    Tone.Warm -> Ink.onWarm
    Tone.Plain -> Ink.accent
    Tone.Remove -> Ink.remove
}

/** One button of a [ButtonRow]: what it says, what it does, how strongly, whether it is busy, and its icon if any. */
data class Act(val label: String, val onClick: () -> Unit, val tone: Tone, val busy: Boolean = false, val glyph: Glyph? = null)

/**
 * Buttons that share a row, each taking its share of the width: the pressed one widens and its neighbours make room, with the
 * fast spatial spring. [connected]: one group, round at its ends and tight where they meet (a question's answers).
 */
@Composable
fun ButtonRow(acts: List<Act>, connected: Boolean = false, heft: Heft = Heft.Large, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (connected) ButtonGroupDefaults.ConnectedSpaceBetween else Space.S)) {
        acts.forEachIndexed { i, a ->
            val press = rememberPress()
            val share by animateFloatAsState(if (press.pressed) PRESSED_SHARE else 1f, Motion.fastSpatial(), label = "share")
            ActionButton(
                a.label, a.onClick, a.tone, Modifier.weight(share), heft, glyph = a.glyph, busy = a.busy, press = press,
                index = if (connected) i else 0, count = if (connected) acts.size else 1,
            )
        }
    }

/**
 * A sheet's buttons, sharing their row: Delete first when there is one, then Cancel, then the one primary (DESIGN.md, Load check: at most
 * three, exactly one primary). Busy shows inside the primary, which waits rather than taking another press.
 */
@Composable
fun Actions(
    primary: String, onPrimary: () -> Unit, cancel: String? = null, onCancel: () -> Unit = {}, remove: String? = null, onRemove: () -> Unit = {},
    busy: Boolean = false,
) = ButtonRow(
    listOfNotNull(
        remove?.let { Act(it, onRemove, Tone.Remove) },
        cancel?.let { Act(it, onCancel, Tone.Tonal) },
        Act(primary, onPrimary, Tone.Main, busy),
    ),
    modifier = Modifier.padding(top = Space.S),
)

/** Up to three answers to a question, as one connected group, the first the primary. */
@Composable
fun Answers(options: List<String>, onPick: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val acts = options.take(3).mapIndexed { i, label -> Act(label, { onPick(i) }, if (i == 0) Tone.Main else Tone.Option) }
    // Side by side while every answer fits whole; otherwise one under another, full width. An answer is never cut short.
    val style = Role.Action.style
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val slot = (maxWidth - ButtonGroupDefaults.ConnectedSpaceBetween * (acts.size - 1)) / acts.size.coerceAtLeast(1)
    val padding = Space.Xl * 2
    val fits = remember(options, style, slot, density, padding) {
        with(density) { acts.all { measurer.measure(it.label, style).size.width.toDp() + padding <= slot } }
    }
    if (fits) ButtonRow(acts, connected = true)
    else Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
        acts.forEach { a -> ActionButton(a.label, a.onClick, a.tone, Modifier.fillMaxWidth(), Heft.Large) }
    }
}

/**
 * An icon you can press, with its spoken label. It presses like every button: a soft disc comes up behind it, its corners morph,
 * the icon settles a little smaller, a light haptic. [filled]: the primary of its place (send), mic-sized, in the accent.
 */
@Composable
fun GlyphButton(label: String, glyph: Glyph, onClick: () -> Unit, modifier: Modifier = Modifier, filled: Boolean = false) {
    val haptic = rememberHaptics()
    val press = rememberPress()
    val disc by animateColorAsState(if (filled) Ink.accent else if (press.pressed) Ink.group else Color.Transparent, Motion.effects(), label = "iconDisc")
    Surface(
        onClick = { haptic(if (filled) Haptic.Commit else Haptic.Tick); onClick() },
        modifier = modifier.marksOrigin().size(if (filled) Measure.Mic else Measure.Touch).semantics { contentDescription = label },
        shape = Corners.button(press.pressed), color = disc, contentColor = if (filled) Ink.onAccent else LocalContentColor.current, interactionSource = press.source,
    ) {
        Box(contentAlignment = Alignment.Center) { Box(Modifier.settles(press)) { GlyphIcon(glyph) } }
    }
}

/** How much wider a pressed button in a shared row grows while its neighbours make room. */
private const val PRESSED_SHARE = 1.25f
