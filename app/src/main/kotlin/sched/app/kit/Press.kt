@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import sched.engine.Look

/*
 * Tap (BLUEPRINT: presses): everything tappable that is not a button. How a press and a hold feel is the gestures' (Gestures.kt);
 * how a change shows is the motion's (Motion.kt).
 */

/**
 * Everything tappable that is not a button: a row, a pill, a block, a day, the date. Its shape is its kind's ([Corners]); a
 * state never changes it. One press (the shape tightens while held, the ripple, a light haptic), one way each state looks,
 * colours that settle instead of snapping, and one short pulse when it has just changed. An unavailable thing still answers a
 * tap, to say why.
 *
 * With [onHold], it also has the one hold (BLUEPRINT: touches): a short press is still a tap; held, it fills from
 * the start edge with a start haptic and light ticks along the way; let go early and the fill drains back and nothing happens;
 * held to the end it commits, shows the tick (done), and then calls [onHold]. A screen reader gets the hold as a named action,
 * [holdLabel]. [becomes] names it as an item that turns into what it opens (a block, a row into its form; Motion: [becomes]).
 */
@Composable
fun Tap(
    onClick: () -> Unit, modifier: Modifier = Modifier, look: Look = Look.REST, base: Color = Ink.group, baseContent: Color = Ink.main,
    shape: Shape = Corners.content, label: String? = null, onHold: (() -> Unit)? = null, holdLabel: String? = null,
    becomes: Any? = null, content: @Composable () -> Unit,
) {
    val haptic = rememberHaptics()
    val press = rememberPress()
    val container by rememberTone(look.container(base), "container")
    val ink by rememberTone(look.content(baseContent), "content")

    // The one hold, and its fill (Gestures: [rememberHold]).
    val hold = rememberHold(onClick, onHold ?: {})
    val tap by rememberUpdatedState(onClick)
    val finish by rememberUpdatedState(onHold)

    // Something that has just changed pulses once (Motion: [pulseOn]).
    val outer = modifier.becomes(becomes).marksOrigin(becomes).pulseOn(look, pulses = look == Look.JUST_HAPPENED).graphicsLayer { alpha = look.fade }
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
    val inner: @Composable () -> Unit = {
        Box(Modifier.drawWithContent {
            drawContent()
            drawFill(ink, hold.fill())
        }) {
            Box(Modifier.fade { if (hold.done) 0f else 1f }) { content() }
            if (hold.done) Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.CHECK) }
        }
    }
    if (onHold == null) Surface(
        onClick = { haptic(Haptic.Tick); onClick() }, modifier = outer, shape = if (press.pressed) Corners.pressed else shape,
        color = container, contentColor = ink, interactionSource = press.source, content = inner,
    ) else Surface(
        modifier = outer
            .then(hold.gesture)
            // One thing to a screen reader, with its words, as a pressable Surface is.
            .semantics(mergeDescendants = true) {
                onClick(label = null) { tap(); true }
                if (holdLabel != null) customActions = listOf(CustomAccessibilityAction(holdLabel) { finish?.invoke(); true })
            },
        shape = if (hold.held) Corners.pressed else shape, color = container, contentColor = ink, content = inner,
    )
}


