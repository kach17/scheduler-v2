@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package sched.app.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/** The dock: a floating toolbar with the mic. The chip and the notice pill above it share its family of colours. */
@Composable
fun FloatingBar(modifier: Modifier = Modifier, fab: @Composable () -> Unit, content: @Composable RowScope.() -> Unit) =
    HorizontalFloatingToolbar(
        expanded = true, floatingActionButton = fab, modifier = modifier,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(), content = content,
    )

/** How long a press must last to count as holding; anything shorter is a tap. */
private const val HOLD_MS = 350L

/**
 * The mic. Hold and tap both work (decision 3): a press starts listening at once; releasing after a hold sends, releasing a
 * tap keeps listening until the next tap or silence. Sliding the finger away cancels and nothing is said.
 * A screen reader's activation acts as a tap.
 */
@Composable
fun MicButton(
    label: String, listening: Boolean, onPress: () -> Unit, onHoldEnd: () -> Unit, onTap: () -> Unit, onSlideAway: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val press by rememberUpdatedState(onPress)
    val holdEnd by rememberUpdatedState(onHoldEnd)
    val tap by rememberUpdatedState(onTap)
    val slide by rememberUpdatedState(onSlideAway)
    val size = Measure.Mic
    val slideAway = with(LocalDensity.current) { size.toPx() * 1.5f }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (listening) Ink.listening else Ink.accent)
            .semantics { contentDescription = label; role = SemanticsRole.Button; onClick(null) { tap(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val startedAt = System.currentTimeMillis()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    press()
                    var away = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > slideAway) away = true
                        if (!change.pressed) break
                    }
                    when {
                        away -> slide()
                        System.currentTimeMillis() - startedAt >= HOLD_MS -> holdEnd()
                        else -> tap()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(Glyph.MIC, if (listening) Ink.onListening else Ink.onAccent) }
}

/** A small floating pill with a label, above the dock: the way back to now. */
@Composable
fun FloatingChip(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    SmallExtendedFloatingActionButton(onClick = onClick, modifier = modifier, containerColor = Ink.chip, contentColor = Ink.onChip) { Text(label) }

/** The one notice: a line and at most one button (the engine's type cannot hold two). */
@Composable
fun NoticePill(text: String, button: String?, onButton: () -> Unit, modifier: Modifier = Modifier) =
    Surface(modifier, shape = CircleShape, color = Ink.notice, contentColor = Ink.onNotice) {
        Row(Modifier.padding(start = Space.L, end = Space.Xs), verticalAlignment = Alignment.CenterVertically) {
            Txt(text, Role.Small, Modifier.padding(vertical = Space.M).weight(1f, fill = false), color = Ink.onNotice, lines = 2)
            if (button != null) TextButton(onButton) { Text(button, color = Ink.noticeAction) }
            else Box(Modifier.padding(end = Space.M))
        }
    }
