package sched.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Shape
import sched.app.kit.ChoiceDialog
import sched.app.kit.ChoiceRow
import sched.app.kit.fitsInPlace
import sched.app.kit.Chevron
import sched.app.kit.DateDialog
import sched.app.kit.DialogWords
import sched.app.kit.Group
import sched.app.kit.SwitchRow
import sched.app.kit.TimeStepsDialog
import sched.app.kit.ValueRow
import sched.engine.Effect
import sched.engine.Picked
import sched.engine.Picker
import sched.engine.RowModel
import sched.engine.Words

val DIALOG_WORDS = DialogWords(done = Words.OK, next = Words.STEP_NEXT, back = Words.BACK, cancel = Words.CANCEL)

/**
 * Rows from the engine's one row model, for every screen (the form, settings, lists). A row shows its value and state; tapping
 * it opens what its [Picker] says (time steps, a choice, a date), toggles, expands or acts at once; a short choice is made in
 * place. Whatever is picked
 * goes back through the row, and its [Effect] to `onEffect`: one way in and one way out for every row there is.
 * `leading` draws one extra first row in the group (the form's title field); the row keyed [busy] shows it is waiting.
 */
@Composable
fun Rows(
    label: String?, rows: List<RowModel>, clock24: Boolean, onEffect: (Effect) -> Unit, busy: String? = null,
    leading: (@Composable (Shape) -> Unit)? = null,
) {
    var open by remember { mutableStateOf<RowModel?>(null) }
    fun picked(row: RowModel, p: Picked) { open = null; onEffect(row.pick(p)) }

    val items: List<RowModel?> = if (leading != null) listOf<RowModel?>(null) + rows else rows
    // Rows come and go as movement (a setup row once granted folds away; the form's More opens its rows).
    Group(label, items, id = { it?.key ?: LEADING }) { row, shape ->
        if (row == null) leading?.invoke(shape)
        else when (val p = row.picker) {
            is Picker.Switch -> SwitchRow(row.label, row.detail, p.on, shape) { on -> picked(row, Picked.Switch(on)) }
            // A short choice is made in place; a longer one opens its dialog.
            is Picker.Choice -> if (fitsInPlace(p.options)) ChoiceRow(row.label, p.options, p.selected, shape) { i -> picked(row, Picked.Choice(i)) }
                else ValueRow(row.label, row.value, shape, { open = row }, row.detail, row.look)
            is Picker.Expand -> ValueRow(row.label, row.value, shape, { picked(row, Picked.Press) }, row.detail, row.look, if (p.open) Chevron.Up else Chevron.Down)
            Picker.Action -> ValueRow(row.label, row.value, shape, { picked(row, Picked.Press) }, row.detail, row.look, Chevron.Forward.takeIf { row.value == null }, busy = row.key == busy)
            else -> ValueRow(row.label, row.value, shape, { open = row }, row.detail, row.look)
        }
    }

    val row = open ?: return
    when (val p = row.picker) {
        is Picker.Times -> TimeStepsDialog(
            p.titles, { step, picked -> if (step == 0) p.first else picked[0].plusMinutes(p.gap.toLong()) }, clock24, DIALOG_WORDS,
            onDone = { picked(row, Picked.Times(it)) }, onDismiss = { open = null },
        )
        is Picker.Choice -> ChoiceDialog(p.title, p.options.indices.toList(), p.selected, { p.options[it] }, Words.CANCEL,
            { picked(row, Picked.Choice(it)) }, { open = null })
        is Picker.Date -> DateDialog(p.initial, DIALOG_WORDS, { picked(row, Picked.Date(it)) }, { open = null })
        else -> {}
    }
}

/** The leading row's place among a group's rows (the form's title field). */
private val LEADING = Any()
