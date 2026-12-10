@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** How strongly a button speaks. One Main per sheet; Remove takes something away and is never the primary. */
enum class Tone { Main, Quiet, Plain, Remove }

/**
 * Every labelled button. A press answers at once with its pressed state and a haptic (UX rule 2); one that commits feels
 * firmer than one that only opens or chooses.
 */
@Composable
fun ActionButton(label: String, onClick: () -> Unit, tone: Tone = Tone.Quiet, modifier: Modifier = Modifier) {
    val haptic = rememberHaptics()
    val press = {
        haptic(if (tone == Tone.Main) Haptic.Commit else Haptic.Tick)
        onClick()
    }
    when (tone) {
        Tone.Main -> Button(press, modifier) { Text(label, maxLines = 1) }
        Tone.Quiet -> OutlinedButton(press, modifier) { Text(label, maxLines = 1) }
        Tone.Plain -> TextButton(press, modifier) { Text(label, maxLines = 1) }
        Tone.Remove -> TextButton(press, modifier, colors = ButtonDefaults.textButtonColors(contentColor = Ink.remove)) { Text(label, maxLines = 1) }
    }
}

/** An icon you can press, with its spoken label. */
@Composable
fun GlyphButton(label: String, glyph: Glyph, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptic = rememberHaptics()
    IconButton({ haptic(Haptic.Tick); onClick() }, modifier.semantics { contentDescription = label }) { GlyphIcon(glyph) }
}

/**
 * A sheet's one row of buttons: Remove on the left when there is one, then Cancel, then the one primary on the right
 * (DESIGN.md: at most three, exactly one primary).
 */
@Composable
fun Actions(
    primary: String, onPrimary: () -> Unit, cancel: String? = null, onCancel: () -> Unit = {}, remove: String? = null, onRemove: () -> Unit = {},
    busy: Boolean = false,
) = Row(Modifier.fillMaxWidth().padding(top = Space.S), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
    if (remove != null) ActionButton(remove, onRemove, Tone.Remove)
    Spacer(Modifier.weight(1f))
    if (cancel != null) ActionButton(cancel, onCancel, Tone.Plain)
    // Busy shows inside the primary itself, which waits rather than taking another press.
    if (busy) Button({}, Modifier.semantics { contentDescription = primary }) { Busy(Ink.onAccent, Modifier.size(Measure.IconSmall + Space.S)) }
    else ActionButton(primary, onPrimary, Tone.Main)
}

/**
 * Up to three answers to a question, as one connected group: round at its ends, tight where they meet, the first the primary.
 * The pressed one grows and its neighbours give way (Material 3 Expressive's button group), with the spatial spring.
 */
@Composable
fun Answers(options: List<String>, onPick: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        val haptic = rememberHaptics()
        options.take(3).forEachIndexed { i, label ->
            val source = remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val weight by animateFloatAsState(if (pressed) PRESSED_WEIGHT else 1f, Motion.fastSpatial(), label = "answer")
            val shape = if (pressed) Corners.pressed else Corners.connected(i, options.size.coerceAtMost(3))
            val click = { haptic(if (i == 0) Haptic.Commit else Haptic.Tick); onPick(i) }
            if (i == 0) Button(click, Modifier.weight(weight), shape = shape, interactionSource = source) { Text(label, maxLines = 1) }
            else FilledTonalButton(click, Modifier.weight(weight), shape = shape, interactionSource = source) { Text(label, maxLines = 1) }
        }
    }

/** How much a pressed answer grows while its neighbours give way. */
private const val PRESSED_WEIGHT = 1.25f
