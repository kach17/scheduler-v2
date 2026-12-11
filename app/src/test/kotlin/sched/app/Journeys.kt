package sched.app

import org.junit.Test
import sched.engine.Dock
import sched.engine.Mode
import sched.engine.Picked
import sched.engine.Setting
import sched.engine.Ring

/**
 * The screen half of BLUEPRINT.md's journeys: the real screen on the real engine, walked the way a person would, checking
 * where they are after each step. Plain JVM (the screen's state is Compose's runtime, which needs no phone).
 */
class Journeys {
    @Test
    fun all() {
        val failed = journeys()
        check(failed.isEmpty()) { failed.joinToString("\n") }
    }
}

/** Every journey; what did not hold, if anything. */
fun journeys(): List<String> {
    val failed = ArrayList<String>()
    fun expect(what: String, ok: Boolean) { if (!ok) failed += what }

    // Settle the to-do list: a step stays in the list and the day stays where it is.
    Stage().apply {
        usualDay(); at(12, 0)
        screen.toggleToDo()
        val day = screen.day
        val row = screen.toDo().earlier.first()
        screen.run(row.step!!.command)
        expect("settle: a step keeps the to-do list open", screen.mode == Mode.ToDo)
        expect("settle: the day does not move", screen.day == day)
        // A row's form, closed, is the list again.
        screen.openItem(screen.toDo().anytime.first().occurrence)
        screen.close()
        expect("settle: a row's form closes back to the list", screen.mode == Mode.ToDo)
    }

    // A question closed is dropped: the next sentence is new.
    Stage().apply {
        usualDay()
        screen.send("remind me to call dad")
        expect("question: asked", screen.mode == Mode.Asking)
        screen.close()
        screen.send("swim tomorrow at 7am")
        expect("question: the next sentence is new", screen.notice?.text?.startsWith("Added") == true)
    }

    // A reminder rings right after a change: it shows at once; the newest is the one on show.
    Stage().apply {
        usualDay()
        screen.send("swim tomorrow at 7am")
        screen.rang(Ring(1, null, "Call mom", "Call mom, now", "09:00", "", true))
        expect("interruptions: the ring shows at once", screen.notice?.text == "Call mom, now")
        screen.send("read a book tomorrow at 8pm")
        expect("interruptions: the newest replaces it", screen.notice?.text?.startsWith("Added") == true)
    }

    // A setting changed on its row says nothing: the row shows it.
    Stage().apply {
        usualDay()
        screen.openSettings()
        val theme = screen.settingsModel().groups.flatMap { it.rows }.first { it.key == Setting.THEME.key }
        screen.apply(theme.pick(Picked.Choice(2)))
        expect("settings: a change on its row has no message", screen.notice == null)
    }

    // The form says only its own replies: a message from before it opened waits for the dock.
    Stage().apply {
        usualDay()
        screen.send("swim tomorrow at 7am")
        screen.toggleToDo()
        screen.openItem(screen.toDo().anytime.first().occurrence)
        expect("form: another's message is not said in the form", !screen.formSays)
    }

    // The widget's mic: after a result the dock says it alone.
    Stage(capture = true).apply {
        usualDay()
        screen.send("swim tomorrow at 7am")
        expect("capture: a result alone, nothing to press", screen.zones.dock == Dock.MESSAGE)
    }

    // Opening at night: the last of today, and tomorrow at its foot.
    Stage().apply {
        usualDay(); add("swim tomorrow at 7am"); at(23, 30)
        expect("night: tomorrow at the foot", screen.dayModel(screen.today).ending.label == "Tomorrow")
    }

    // Android closes the app: where you were and the form come back.
    Stage().apply {
        usualDay()
        screen.toggleToDo()
        screen.openItem(screen.toDo().anytime.first().occurrence)
        screen.forms.edit { it.copy(title = "Buy oat milk") }
        val kept = screen.saved()
        val again = Stage().also { it.usualDay() }
        again.screen.restore(kept)
        expect("surviving: the form comes back as it was", again.screen.forms.draft?.title == "Buy oat milk")
        expect("surviving: over the list it was opened from", again.screen.nav.stack == listOf(Mode.Day, Mode.ToDo, Mode.Editing))
    }

    return failed
}
