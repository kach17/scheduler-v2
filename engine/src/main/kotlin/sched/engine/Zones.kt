package sched.engine

/**
 * What the app is doing: exactly one thing at a time (UX rule 1). Kept as one value, so two things can never both be on.
 * Listening remembers what it was started from, so a spoken answer to a question keeps the question showing.
 */
sealed interface Mode {
    data object Day : Mode
    data class Listening(val over: Mode) : Mode
    data class Asking(val question: Focus.Asking) : Mode
    /** A list to read. `fromTop`: opened from the top (a pill), so it drops down there; otherwise it rises from the bottom. */
    data class Reading(val list: Focus.Reading, val fromTop: Boolean = false) : Mode
    /** The keyboard, in the dock's place; it may be answering a question. */
    data class Typing(val question: Focus.Asking?) : Mode
    /** The one form, in the dock's place. */
    data object Editing : Mode
    data object Month : Mode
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

/** What takes the bottom of the screen. */
enum class Bottom { DOCK, QUESTION, READING, KEYBOARD, FORM, NONE }

/** What lies over the title and timeline: a panel dropped from the top (the month, a list from a pill), or a screen of its own. */
enum class Layer { MONTH, LIST, SETTINGS, FIRST_RUN }

/**
 * Which zone shows what, for each mode: the UX spec's focus table as data, so every part follows it and a check can hold it.
 * `chip` is the way back to today, shown only when away from it and nothing else needs the space.
 */
data class Zones(
    val bottom: Bottom,
    val notice: Boolean,
    val chip: Boolean,
    val dimmed: Boolean,
    /** While something is open over the day (a question, a list, the keyboard, the form), a tap on the timeline closes it and does nothing else. */
    val tapCloses: Boolean = false,
    val reading: Focus.Reading? = null,
    val layer: Layer? = null,
    /** The question the bottom sheet or the keyboard shows, if any. */
    val question: Focus.Asking? = null,
) {
    companion object {
        fun of(mode: Mode, awayFromToday: Boolean): Zones = when (mode) {
            Mode.Day -> Zones(Bottom.DOCK, notice = true, chip = awayFromToday, dimmed = false)
            // The dock becomes the listening bar; notice and chip step aside; the timeline dims. Answering a question by voice
            // keeps the question sheet, which shows the words.
            is Mode.Listening -> when (val over = mode.over) {
                is Mode.Asking -> Zones(Bottom.QUESTION, notice = false, chip = false, dimmed = true, question = over.question)
                else -> Zones(Bottom.DOCK, notice = false, chip = false, dimmed = true)
            }
            // Everything that opens over the day dims it, and a tap on the dimmed day closes what is open.
            is Mode.Asking -> Zones(Bottom.QUESTION, notice = true, chip = false, dimmed = true, tapCloses = true, question = mode.question)
            is Mode.Reading ->
                if (mode.fromTop) Zones(Bottom.DOCK, notice = true, chip = false, dimmed = true, tapCloses = true, reading = mode.list, layer = Layer.LIST)
                else Zones(Bottom.READING, notice = true, chip = false, dimmed = true, tapCloses = true, reading = mode.list)
            is Mode.Typing -> Zones(Bottom.KEYBOARD, notice = true, chip = false, dimmed = true, tapCloses = true, question = mode.question)
            Mode.Editing -> Zones(Bottom.FORM, notice = true, chip = false, dimmed = true, tapCloses = true)
            // Choosing a day: the month drops down under the top bar; the dock stays below.
            Mode.Month -> Zones(Bottom.DOCK, notice = true, chip = false, dimmed = true, tapCloses = true, layer = Layer.MONTH)
            Mode.Settings -> Zones(Bottom.NONE, notice = true, chip = false, dimmed = false, layer = Layer.SETTINGS)
            Mode.FirstRun -> Zones(Bottom.NONE, notice = false, chip = false, dimmed = false, layer = Layer.FIRST_RUN)
        }
    }
}
