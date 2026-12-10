@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import sched.engine.Look

/**
 * The dock: the only place adding starts. The keyboard and the mic in Material's floating toolbar; the hold label beside them
 * until the first add; while listening, the words as they are heard, in the same place.
 */
@Composable
fun Dock(heard: String?, hint: String?, typeLabel: String, onType: () -> Unit, mic: @Composable () -> Unit) =
    HorizontalFloatingToolbar(expanded = true, floatingActionButton = mic, colors = FloatingToolbarDefaults.standardFloatingToolbarColors()) {
        if (heard != null) Txt(heard, Role.Body, Modifier.padding(horizontal = Space.M).widthIn(max = Measure.Heard), lines = 2)
        else {
            GlyphButton(typeLabel, Glyph.KEYBOARD, onType)
            if (hint != null) Txt(hint, Role.Label, Modifier.padding(end = Space.S), lines = 1)
        }
    }

/** How long a press must last to count as holding; anything shorter is a tap. */
private const val HOLD_MS = 350L

/**
 * The mic. Hold and tap both work (decision 3): a press starts listening at once; releasing after a hold sends, a tap keeps
 * listening until silence or the next tap. Sliding away cancels and nothing is said. A screen reader's activation is a tap.
 * Unavailable (no permission, no speech service), it fades like anything unavailable, and a press says why.
 */
@Composable
fun MicButton(label: String, listening: Boolean, look: Look, onPress: () -> Unit, onHoldEnd: () -> Unit, onTap: () -> Unit, onSlideAway: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val press by rememberUpdatedState(onPress)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val tap by rememberUpdatedState(onTap)
    val slide by rememberUpdatedState(onSlideAway)
    val size = Measure.Mic
    val away = with(LocalDensity.current) { size.toPx() * 1.5f }
    Box(
        Modifier.size(size).alpha(look.fade).clip(MaterialTheme.shapes.large)
            .background(if (listening) Ink.accentSoft else Ink.accent)
            .semantics { contentDescription = label; role = SemanticsRole.Button; onClick(null) { tap(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val startedAt = System.currentTimeMillis()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    press()
                    var slidAway = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > away) slidAway = true
                        if (!change.pressed) break
                    }
                    when {
                        slidAway -> slide()
                        System.currentTimeMillis() - startedAt >= HOLD_MS -> holdEnd()
                        else -> tap()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(Glyph.MIC, if (listening) Ink.onAccentSoft else Ink.onAccent) }
}

/** The one notice: Material's snackbar, one line, at most one button. Announced politely to a screen reader. */
@Composable
fun Notice(text: String, button: String?, onButton: () -> Unit) =
    Snackbar(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        action = button?.let { label ->
            { TextButton(onButton, colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)) { Text(label) } }
        },
    ) { Text(text, maxLines = 2) }

/** The way back to now, above the notice. Both can show at once. */
@Composable
fun BackChip(label: String, onClick: () -> Unit) =
    SmallExtendedFloatingActionButton(onClick = onClick, containerColor = Ink.accentSoft, contentColor = Ink.onAccentSoft) { Text(label) }

/**
 * A sheet: one task at a time. Sized by its content (a list by `listRows`); what does not fit scrolls, and its buttons stay in view under it. When it
 * can be closed, its handle drags it down; Back and a tap outside are the screen's one rule for whatever is on top. A screen reader is
 * told its title when it opens and reads it as one group.
 */
@Composable
fun Sheet(
    title: String?, onClose: (() -> Unit)?, modifier: Modifier = Modifier, listRows: Float? = null,
    actions: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    // A list stops at three and a half rows: the half row shows there is more.
    val cap = listRows?.let { Modifier.heightIn(max = (Measure.Touch + Space.S + Space.Xxs) * it) } ?: Modifier
    var drag by remember { mutableFloatStateOf(0f) }
    val closeAt = with(LocalDensity.current) { Measure.Touch.toPx() * 2 }
    val dragging = if (onClose == null) Modifier else Modifier.draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { d -> drag = (drag + d).coerceAtLeast(0f) },
        onDragStopped = { if (drag > closeAt) onClose(); drag = 0f },
    )
    Surface(
        modifier.fillMaxWidth().offset { IntOffset(0, drag.roundToInt()) }.semantics { paneTitle = title ?: ""; isTraversalGroup = true },
        shape = MaterialTheme.shapes.extraLarge, color = Ink.raised,
    ) {
        Column(Modifier.padding(start = Space.L, end = Space.L, bottom = Space.M)) {
            Box(Modifier.fillMaxWidth().then(dragging), contentAlignment = Alignment.Center) {
                if (onClose != null) BottomSheetDefaults.DragHandle() else Box(Modifier.padding(top = Space.L))
            }
            if (title != null) Txt(title, Role.Item, Modifier.padding(bottom = Space.S), heading = true)
            Column(Modifier.weight(1f, fill = false).then(cap).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.S), content = content)
            if (actions != null) actions()
        }
    }
}
