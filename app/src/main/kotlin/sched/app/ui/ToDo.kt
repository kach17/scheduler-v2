package sched.app.ui

import androidx.compose.runtime.Composable
import sched.app.kit.Act
import sched.app.kit.ButtonRow
import sched.app.kit.Empty
import sched.app.kit.Heft
import sched.app.kit.Tone
import sched.app.kit.Group
import sched.app.kit.StepRow
import sched.engine.ToDoModel
import sched.engine.Words

/**
 * The to-do list, grown from its button in the top bar, or from the dock on the capture screen (SCREENS.md, Top bar). Earlier
 * first, each row with its one step, and one step for the whole pile once there are a few; then Anytime. A row opens its form, where anything else about it is settled.
 */
@Composable
fun ToDoList(screen: Screen, m: ToDoModel) {
    if (m.count == 0) return Empty(Words.NOTHING_PLANNED)
    if (m.earlier.isNotEmpty()) Group(Words.EARLIER, m.earlier) { r, shape ->
        StepRow(r.title, r.detail, r.step?.label, shape, { screen.openItem(r.occurrence) }, { r.step?.let(screen::step) })
    }
    // A pile gets one step: everything in Earlier to the same time tomorrow, with one Undo.
    m.all?.let { all -> ButtonRow(listOf(Act(all.label, { screen.step(all) }, Tone.Tonal)), heft = Heft.Regular) }
    if (m.anytime.isNotEmpty()) Group(Words.ANYTIME, m.anytime) { r, shape ->
        StepRow(r.title, r.detail, null, shape, { screen.openItem(r.occurrence) }, {})
    }
}
