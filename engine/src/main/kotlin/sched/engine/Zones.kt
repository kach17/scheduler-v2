package sched.engine

/** What the top bar has grown into. */
enum class Top { REST, MONTH, TODO }

/** What the dock has grown into. Busy and a message are what the dock shows at rest or while listening, not sizes. */
enum class Dock {
    REST, LISTENING, QUESTION, ANSWER, TYPING, FORM, NONE,
    /** The capture screen after a result: the message alone, then it closes. */
    MESSAGE,
}

/** A screen of its own, in place of the day. */
enum class Layer { SETTINGS, FIRST_RUN }

/**
 * What the two containers show, for each mode (BLUEPRINT.md, The parts). At most one of them is grown; while one is, the
 * timeline steps back and a tap on it closes what is open. `today` is the bar's way back to now, shown only at rest.
 */
data class Zones(
    val top: Top,
    val dock: Dock,
    /** The dock may show a message: only at rest. */
    val message: Boolean,
    val today: Boolean,
    val stepBack: Boolean,
    val tapCloses: Boolean,
    val layer: Layer? = null,
    val reading: Focus.Reading? = null,
    /** The question the dock shows, as a question or while typing. */
    val question: Focus.Asking? = null,
) {
    companion object {
        private fun grown(top: Top = Top.REST, dock: Dock = Dock.REST, question: Focus.Asking? = null, reading: Focus.Reading? = null) =
            Zones(top, dock, message = false, today = false, stepBack = true, tapCloses = true, question = question, reading = reading)

        /**
         * [question]: the one the engine holds, if any (it owns it; the screen never keeps a copy). [finished]: in [capture], the
         * message on show is a result, not a failure, so the dock says it alone, with nothing more to press.
         */
        fun of(nav: Nav, awayFromNow: Boolean, question: Focus.Asking? = null, capture: Boolean = false, finished: Boolean = false): Zones =
            when (val mode = nav.top) {
                Mode.Day -> Zones(Top.REST, if (capture && finished) Dock.MESSAGE else Dock.REST, message = true, today = awayFromNow, stepBack = false, tapCloses = false)
                // Listening keeps whatever it was pressed in, so the mic under the finger stays; a tap does not end it.
                Mode.Listening -> when (nav.under) {
                    Mode.Asking -> grown(dock = Dock.QUESTION, question = question).copy(tapCloses = false)
                    else -> grown(dock = Dock.LISTENING).copy(tapCloses = false)
                }
                Mode.Asking -> grown(dock = Dock.QUESTION, question = question)
                is Mode.Reading -> grown(dock = Dock.ANSWER, reading = mode.list)
                // The keyboard over a question answers it, and says it above the field.
                Mode.Typing -> grown(dock = Dock.TYPING, question = question.takeIf { nav.under == Mode.Asking })
                // The form is about one block: the day draws the others stepped back and that one in front, so the form and its block
                // read as one thing. So the day as a whole does not step back.
                Mode.Editing -> grown(dock = Dock.FORM).copy(stepBack = false)
                // The dock stays at rest under what the top bar grew into, so a reply (a to-do step's Undo) shows at once.
                Mode.Month -> grown(top = Top.MONTH).copy(message = true)
                Mode.ToDo -> grown(top = Top.TODO).copy(message = true)
                Mode.Settings -> Zones(Top.REST, Dock.NONE, message = true, today = false, stepBack = false, tapCloses = false, layer = Layer.SETTINGS)
                Mode.FirstRun -> Zones(Top.REST, Dock.NONE, message = false, today = false, stepBack = false, tapCloses = false, layer = Layer.FIRST_RUN)
            }

        /** Where the dock has the mic: only where speaking is the next thing to do. */
        fun hasMic(d: Dock) = d == Dock.REST || d == Dock.LISTENING || d == Dock.QUESTION
    }
}
