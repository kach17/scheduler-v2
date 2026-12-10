package sched.engine

/**
 * What the app is doing: exactly one thing at a time. Kept as one value, so two things can never both be open.
 * Listening remembers what it was started from, so a spoken answer to a question keeps the question showing.
 */
sealed interface Mode {
    data object Day : Mode
    data class Listening(val over: Mode) : Mode
    data class Asking(val question: Focus.Asking) : Mode
    /** An answer to something said or typed: a list, grown from the dock. */
    data class Reading(val list: Focus.Reading) : Mode
    /** The keyboard, in the dock; it may be answering a question. */
    data class Typing(val question: Focus.Asking?) : Mode
    /** The one form, grown from the dock. */
    data object Editing : Mode
    /** The month, grown from the title. */
    data object Month : Mode
    /** The to-do list, grown from its button. */
    data object ToDo : Mode
    data object Settings : Mode
    data object FirstRun : Mode

    /** Where an engine reply moves the app from here. */
    fun after(reply: Reply): Mode = when (val f = reply.focus) {
        is Focus.Asking -> if (this is Typing) Typing(f) else Asking(f)
        is Focus.Reading -> Reading(f)
        is Focus.Day -> if (this == Settings) this else Day
        // No new focus: an open question was answered or dropped; anything else stays where it is.
        null -> if (this is Asking || (this is Typing && question != null)) Day else this
    }
}

/** What the top bar has grown into. */
enum class Top { REST, MONTH, TODO }

/** What the dock has grown into. Busy and a message are what the dock shows at rest or while listening, not sizes. */
enum class Dock { REST, LISTENING, QUESTION, ANSWER, TYPING, FORM, NONE }

/** A screen of its own, in place of the day. */
enum class Layer { SETTINGS, FIRST_RUN }

/**
 * What the two containers show, for each mode (DESIGN.md, The system). At most one of them is grown; while one is, the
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

        fun of(mode: Mode, awayFromNow: Boolean): Zones = when (mode) {
            Mode.Day -> Zones(Top.REST, Dock.REST, message = true, today = awayFromNow, stepBack = false, tapCloses = false)
            // Listening is not closed by a tap: letting go or sliding away ends it.
            is Mode.Listening -> when (val over = mode.over) {
                is Mode.Asking -> grown(dock = Dock.QUESTION, question = over.question).copy(tapCloses = false)
                else -> grown(dock = Dock.LISTENING).copy(tapCloses = false)
            }
            is Mode.Asking -> grown(dock = Dock.QUESTION, question = mode.question)
            is Mode.Reading -> grown(dock = Dock.ANSWER, reading = mode.list)
            is Mode.Typing -> grown(dock = Dock.TYPING, question = mode.question)
            // The form is about one block: the day draws the others stepped back and that one in front, so the form and its block
            // read as one thing. So the day as a whole does not step back.
            Mode.Editing -> grown(dock = Dock.FORM).copy(stepBack = false)
            Mode.Month -> grown(top = Top.MONTH)
            Mode.ToDo -> grown(top = Top.TODO)
            Mode.Settings -> Zones(Top.REST, Dock.NONE, message = true, today = false, stepBack = false, tapCloses = false, layer = Layer.SETTINGS)
            Mode.FirstRun -> Zones(Top.REST, Dock.NONE, message = false, today = false, stepBack = false, tapCloses = false, layer = Layer.FIRST_RUN)
        }
    }
}
