package sched.app.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import sched.engine.Look

/** Where a row sits in its group: its outer corners are round, the ones it shares with a neighbour are tight. */
@Composable
fun groupShape(index: Int, count: Int): Shape {
    val big = MaterialTheme.shapes.large
    val small = MaterialTheme.shapes.extraSmall
    return RoundedCornerShape(
        topStart = if (index == 0) big.topStart else small.topStart,
        topEnd = if (index == 0) big.topEnd else small.topEnd,
        bottomStart = if (index == count - 1) big.bottomStart else small.bottomStart,
        bottomEnd = if (index == count - 1) big.bottomEnd else small.bottomEnd,
    )
}

/**
 * Rows that belong together, in one container colour with small gaps and corners by position, under an optional quiet label.
 * Each item draws one row in the shape it is given.
 */
@Composable
fun <T> Group(label: String?, items: List<T>, modifier: Modifier = Modifier, row: @Composable (T, Shape) -> Unit) =
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.Xxs)) {
        if (label != null) Txt(label, Role.Label, Modifier.padding(start = Space.L, top = Space.L, bottom = Space.Xs), heading = true)
        items.forEachIndexed { i, item -> row(item, groupShape(i, items.size)) }
    }

/**
 * One row: its label (and a quiet line under it), and on the right what it holds now, or a chevron when it opens something.
 * Its state is a [Look]: changed shows the value in the accent, needs-you is warm.
 */
@Composable
fun ValueRow(label: String, value: String?, shape: Shape, onClick: () -> Unit, detail: String? = null, look: Look = Look.REST, chevron: Chevron? = null) =
    Tap(onClick, Modifier.fillMaxWidth(), look, shape = shape) {
        Row(Modifier.heightIn(min = Measure.Touch + Space.S).padding(horizontal = Space.L, vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(label, Role.Body, ink = Color.Unspecified)
                if (detail != null) Txt(detail, Role.Quiet, ink = if (look == Look.NEEDS_YOU) Ink.onWarm else Ink.quiet)
            }
            if (value != null) Txt(value, Role.Body, Modifier.padding(start = Space.M), ink = look.valueInk(), lines = 1)
            if (chevron != null) ChevronIcon(chevron)
        }
    }

/** A row that is one switch: the whole row toggles it, the switch only shows its state. Same press and haptic as any row. */
@Composable
fun SwitchRow(label: String, detail: String?, on: Boolean, shape: Shape, onChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Surface(
        checked = on, onCheckedChange = { haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff); onChange(it) },
        modifier = Modifier.fillMaxWidth(), shape = shape, color = Ink.group,
    ) {
        Row(Modifier.heightIn(min = Measure.Touch + Space.S).padding(horizontal = Space.L, vertical = Space.S), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Txt(label, Role.Body)
                if (detail != null) Txt(detail, Role.Quiet)
            }
            Switch(checked = on, onCheckedChange = null)
        }
    }
}

/**
 * The title field, as the first row of its group: one line, a sentence's capital. A missing title needs you: the row turns warm
 * and says so, the same as a missing time (never red: red only takes something away).
 */
@Composable
fun TitleField(value: String, onValue: (String) -> Unit, label: String, problem: String?, shape: Shape, focus: FocusRequester? = null, onDone: () -> Unit = {}) {
    val look = if (problem != null) Look.NEEDS_YOU else Look.REST
    val container = look.container(Ink.group)
    TextField(
        value = value, onValueChange = onValue, singleLine = true, shape = shape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container, unfocusedContainerColor = container,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
        label = { Text(label) }, supportingText = if (problem != null) ({ Text(problem) }) else null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

/** The line to type a sentence into, with its send button: the keyboard's own key sends too. */
@Composable
fun SentenceField(value: String, onValue: (String) -> Unit, hint: String, sendLabel: String, onSend: () -> Unit, focus: FocusRequester) =
    OutlinedTextField(
        value = value, onValueChange = onValue, singleLine = true, shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text(hint) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        trailingIcon = { GlyphButton(sendLabel, Glyph.SEND, onSend) },
    )
