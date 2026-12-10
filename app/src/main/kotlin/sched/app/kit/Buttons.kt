@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
    val haptic = LocalHapticFeedback.current
    val press = {
        haptic.performHapticFeedback(if (tone == Tone.Main) HapticFeedbackType.Confirm else HapticFeedbackType.VirtualKey)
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
    val haptic = LocalHapticFeedback.current
    IconButton({ haptic.performHapticFeedback(HapticFeedbackType.VirtualKey); onClick() }, modifier.semantics { contentDescription = label }) { GlyphIcon(glyph) }
}

/**
 * A sheet's one row of buttons: Remove on the left when there is one, then Cancel, then the one primary on the right
 * (DESIGN.md: at most three, exactly one primary).
 */
@Composable
fun Actions(primary: String, onPrimary: () -> Unit, cancel: String? = null, onCancel: () -> Unit = {}, remove: String? = null, onRemove: () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(top = Space.S), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
        if (remove != null) ActionButton(remove, onRemove, Tone.Remove)
        Spacer(Modifier.weight(1f))
        if (cancel != null) ActionButton(cancel, onCancel, Tone.Plain)
        ActionButton(primary, onPrimary, Tone.Main)
    }
