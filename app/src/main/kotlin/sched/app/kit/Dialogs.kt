@file:OptIn(ExperimentalMaterial3Api::class)

package sched.app.kit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role as SemanticsRole
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** The words every dialog needs. The kit takes them from the caller, so all wording stays in one file. */
data class DialogWords(val done: String, val next: String, val back: String, val cancel: String)

/** A short list of choices: tapping one picks it and closes. The current one is marked. */
@Composable
fun <T> ChoiceDialog(title: String, options: List<T>, selected: T, label: (T) -> String, cancel: String, onPick: (T) -> Unit, onDismiss: () -> Unit) =
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.selectableGroup()) {
                options.forEach { o ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Measure.Touch).selectable(o == selected, role = SemanticsRole.RadioButton, onClick = { onPick(o) }),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = o == selected, onClick = null)
                        Spacer(Modifier.width(Space.M))
                        Text(label(o))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onDismiss) { Text(cancel) } },
    )

/** The date picker. Its dates are UTC midnights, so they convert both ways without the local zone. */
@Composable
fun DateDialog(initial: LocalDate, words: DialogWords, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({ state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } }) { Text(words.done) }
        },
        dismissButton = { TextButton(onDismiss) { Text(words.cancel) } },
    ) { DatePicker(state = state) }
}

/**
 * Time pickers in steps: each says Next and the last Done; after the first, the left button goes back a step. Sleep hours use
 * two (sleep, wake), an item two (starts, ends) or one. `initial` sees what was picked already, so an end can start from the
 * new start plus the old length. The dial and the keyboard toggle, so a time can be typed and read by a screen reader.
 */
@Composable
fun TimeStepsDialog(
    titles: List<String>, initial: (step: Int, picked: List<LocalTime>) -> LocalTime, clock24: Boolean, words: DialogWords,
    onDone: (List<LocalTime>) -> Unit, onDismiss: () -> Unit,
) {
    val picked = remember { mutableStateListOf<LocalTime>() }
    var mode by remember { mutableStateOf(TimePickerDisplayMode.Picker) }
    val step = picked.size.coerceAtMost(titles.lastIndex)
    key(step) {
        val from = initial(step, picked.toList())
        val state = rememberTimePickerState(from.hour, from.minute, is24Hour = clock24)
        val last = step == titles.lastIndex
        TimePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton({
                    picked.add(LocalTime.of(state.hour, state.minute))
                    if (last) onDone(picked.toList())
                }) { Text(if (last) words.done else words.next) }
            },
            dismissButton = {
                if (step > 0) TextButton({ picked.removeAt(picked.lastIndex) }) { Text(words.back) }
                else TextButton(onDismiss) { Text(words.cancel) }
            },
            modeToggleButton = {
                TimePickerDialogDefaults.DisplayModeToggle(
                    onDisplayModeChange = { mode = if (mode == TimePickerDisplayMode.Picker) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker },
                    displayMode = mode,
                )
            },
            title = { Txt(titles[step], Role.Label, heading = true) },
        ) { if (mode == TimePickerDisplayMode.Picker) TimePicker(state = state) else TimeInput(state = state) }
    }
}
