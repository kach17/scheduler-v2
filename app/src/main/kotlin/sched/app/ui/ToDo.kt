package sched.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import sched.app.kit.ActionButton
import sched.app.kit.Empty
import sched.app.kit.Tone
import sched.app.kit.Group
import sched.app.kit.StepRow
import sched.engine.Occurrence
import sched.engine.ToDoModel
import sched.engine.ToDoRow
import sched.engine.finishable
import sched.engine.Words

/**
 * The to-do list, grown from its button in the top bar, or from the dock on the capture screen (SCREENS.md, Top bar). Earlier
 * first, each row with its one step, and one step for the whole pile once there are a few; then Anytime. A row opens its form,
 * where anything else about it is settled; holding it finishes it, as holding a block does.
 */
@Composable
fun ToDoList(screen: Screen, m: ToDoModel) {
    if (m.count == 0) return Empty(Words.NOTHING_PLANNED)
    val away = { r: ToDoRow -> rowOrigin(r.occurrence) != screen.becoming }
    if (m.earlier.isNotEmpty()) Group(Words.EARLIER, m.earlier, id = { rowOrigin(it.occurrence) }, shown = away) { r, shape ->
        StepRow(
            r.title, r.detail, r.step?.label, shape, { screen.openItem(r.occurrence) }, { r.step?.let { screen.run(it.command) } }, stepTone = Tone.Plain,
            onFinish = finishing(screen, r.occurrence), finishLabel = Words.FINISH, becomes = rowOrigin(r.occurrence),
        )
    }
    // A pile gets one step: everything in Earlier to the same time tomorrow, with one Undo.
    m.all?.let { all -> ActionButton(all.label, { screen.run(all.command) }, Tone.Tonal, Modifier.fillMaxWidth()) }
    if (m.anytime.isNotEmpty()) Group(Words.ANYTIME, m.anytime, id = { rowOrigin(it.occurrence) }, shown = away) { r, shape ->
        StepRow(
            r.title, r.detail, null, shape, { screen.openItem(r.occurrence) }, {}, onFinish = finishing(screen, r.occurrence), finishLabel = Words.FINISH,
            becomes = rowOrigin(r.occurrence),
        )
    }
}

/** Holding a row finishes it, wherever it shows, when it can be finished (the engine says which). */
fun finishing(screen: Screen, o: Occurrence): (() -> Unit)? = if (o.finishable) ({ screen.finish(o) }) else null
