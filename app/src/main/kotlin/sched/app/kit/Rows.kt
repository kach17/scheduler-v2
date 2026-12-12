package sched.app.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import sched.engine.Look

/**
 * Rows that belong together, in one container colour with small gaps and corners by position, under an optional quiet label.
 * Each item draws one row in the shape it is given. With [id], change shows as movement, as on the day (Motion: [Changing]): a
 * new row comes in, one that went (settled, finished) folds away where it was, and the others make room.
 */
@Composable
fun <T> Group(
    label: String?, items: List<T>, modifier: Modifier = Modifier, id: ((T) -> Any)? = null, shown: (T) -> Boolean = { true },
    row: @Composable (T, Shape) -> Unit,
) =
    // A row that goes (a setup row once granted) folds away instead of vanishing.
    Column(modifier.fillMaxWidth().resizes(), verticalArrangement = Arrangement.spacedBy(Space.Xxs)) {
        if (label != null) Txt(label, Role.Label, Modifier.padding(start = Space.L, top = Space.L, bottom = Space.Xs), heading = true)
        if (id == null) items.forEachIndexed { i, item -> Box(Modifier.fillMaxWidth().staggerIn(i)) { row(item, Corners.row(i, items.size)) } }
        else Changing(items, id, shown) { item, i, n -> Box(Modifier.fillMaxWidth().staggerIn(i)) { row(item, Corners.row(i, n)) } }
    }

/**
 * One row: its label, what it holds now under it (or a quiet line), and a chevron at the end when it opens something. Its state
 * is a [Look]: changed shows the value in the accent, needs-you is warm. Busy shows at the end while the phone answers. With
 * [onFinish], holding it finishes what it is, as holding a block does.
 */
@Composable
fun ValueRow(
    label: String, value: String?, shape: Shape, onClick: () -> Unit, detail: String? = null, look: Look = Look.REST, chevron: Chevron? = null,
    busy: Boolean = false, onFinish: (() -> Unit)? = null, finishLabel: String? = null, becomes: Any? = null,
) = Tap(onClick, Modifier.fillMaxWidth(), look, shape = shape, onHold = onFinish, holdLabel = finishLabel, becomes = becomes) {
    RowLayout(
        label, detail, if (look == Look.NEEDS_YOU) Ink.onWarm else Ink.quiet,
        value = if (value != null) ({ Txt(value, Role.Quiet, ink = look.valueInk()) }) else null,
        held = if (busy) ({ _ -> BusyOr(true, look.valueInk()) {} }) else null,
        end = if (chevron != null && !busy) ({ ChevronIcon(chevron) }) else null,
    )
}

/**
 * A short choice made in place (the theme): its label, and the choices under it as one connected group, the one chosen filled
 * with a tick. Longer choices open a dialog instead ([fitsInPlace]).
 */
@Composable
fun ChoiceRow(label: String, options: List<String>, selected: Int, shape: Shape, onPick: (Int) -> Unit) =
    Surface(Modifier.fillMaxWidth(), shape = shape, color = Ink.group) {
        Column(Modifier.padding(start = Space.L, end = Space.M, top = Space.M, bottom = Space.M), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            Txt(label, Role.Body, ink = Color.Unspecified, heading = true)
            ButtonRow(
                options.mapIndexed { i, o -> Act(o, { onPick(i) }, if (i == selected) Tone.Main else Tone.Option, glyph = Glyph.CHECK.takeIf { i == selected }) },
                connected = true, heft = Heft.Regular,
            )
        }
    }

/** A choice short enough to be made in place: up to three choices of one or two words. */
fun fitsInPlace(options: List<String>): Boolean = options.size in 2..IN_PLACE_MAX && options.all { it.length <= IN_PLACE_LETTERS }

private const val IN_PLACE_MAX = 3
private const val IN_PLACE_LETTERS = 10

/**
 * A row with one step that settles it (a to-do row, a permission): its icon if any, its title and quiet line (a tap opens
 * it), and the step as a button at the end (tonal, or plain words for a to-do row). The step is busy in itself while it works; once done the row turns soft
 * accent and a tick takes the step's place. With [onFinish], holding it finishes what it is, as holding a block does.
 */
@Composable
fun StepRow(
    label: String, detail: String?, step: String?, shape: Shape, onClick: () -> Unit, onStep: () -> Unit,
    glyph: Glyph? = null, busy: Boolean = false, done: Boolean = false, stepTone: Tone = Tone.Tonal,
    onFinish: (() -> Unit)? = null, finishLabel: String? = null, becomes: Any? = null,
) = Tap(
    onClick, Modifier.fillMaxWidth(), shape = shape, base = if (done) Ink.accentSoft else Ink.group, baseContent = if (done) Ink.onAccentSoft else Ink.main,
    onHold = onFinish, holdLabel = finishLabel, becomes = becomes,
) {
    RowLayout(
        label, detail, Color.Unspecified, glyph, endPadding = Space.S,
        held = when {
            done -> { _ -> GlyphIcon(Glyph.CHECK) }
            step != null -> { _ -> ActionButton(step, onStep, stepTone, busy = busy) }
            else -> null
        },
    )
}

/** A row that is one switch: the whole row toggles it, the switch only shows its state. Same press and haptic as any row. */
@Composable
fun SwitchRow(label: String, detail: String?, on: Boolean, shape: Shape, onChange: (Boolean) -> Unit) {
    val haptic = rememberHaptics()
    val press = rememberPress()
    Surface(
        checked = on, onCheckedChange = { haptic(Haptic.Tick); onChange(it) },
        modifier = Modifier.fillMaxWidth(), shape = if (press.pressed) Corners.pressed else shape, color = Ink.group, interactionSource = press.source,
    ) {
        RowLayout(label, detail, Ink.quiet, end = { Switch(checked = on, onCheckedChange = null) })
    }
}

/**
 * Every row's layout: an icon if any, the label, its [value] and quiet line under it, then what the row [held] (a step), and its
 * [end] (a chevron, a switch). At large text sizes what it holds goes under the words too, so no word has to break in half; the
 * end stays at the end.
 */
@Composable
private fun RowLayout(
    label: String, detail: String?, detailInk: Color, glyph: Glyph? = null, endPadding: Dp = Space.L,
    value: (@Composable () -> Unit)? = null, held: (@Composable (stacked: Boolean) -> Unit)? = null, end: (@Composable () -> Unit)? = null,
) {
    val stacked = LocalDensity.current.fontScale >= STACK_AT
    Row(
        Modifier.heightIn(min = Measure.Touch + Space.S).padding(start = Space.L, end = endPadding, top = Space.S, bottom = Space.S),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M),
    ) {
        if (glyph != null) GlyphIcon(glyph)
        Column(Modifier.weight(1f)) {
            Txt(label, Role.Body, ink = Color.Unspecified)
            value?.invoke()
            if (detail != null) Txt(detail, Role.Quiet, ink = detailInk)
            if (stacked) held?.invoke(true)
        }
        if (!stacked) held?.invoke(false)
        end?.invoke()
    }
}

private const val STACK_AT = 1.5f

/**
 * The one text field, as a row: the form's title (the first row of its group) and the typing sheet's line are the same thing.
 * One line, a sentence's capital; the keyboard's own key does [action] ([onAction]). A [problem] needs you: the row turns warm
 * and says so, the same as a missing time (never red: red only takes something away).
 */
@Composable
fun Field(
    value: String, onValue: (String) -> Unit, label: String, shape: Shape, modifier: Modifier = Modifier, problem: String? = null,
    focus: FocusRequester? = null, action: ImeAction = ImeAction.Done, onAction: (() -> Unit)? = null,
) {
    val look = if (problem != null) Look.NEEDS_YOU else Look.REST
    val container = look.container(Ink.group)
    TextField(
        value = value, onValueChange = onValue, singleLine = true, shape = shape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container, unfocusedContainerColor = container,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
        label = { Text(label) }, supportingText = if (problem != null) ({ Text(problem) }) else null,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = action),
        keyboardActions = if (onAction != null) KeyboardActions(onAny = { onAction() }) else KeyboardActions.Default,
    )
}
