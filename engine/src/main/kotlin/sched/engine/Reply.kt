package sched.engine

import java.time.LocalDate

/** Where an input came from. It changes delivery only: an answer to a voice command is also spoken. */
/** Where an input came from. [SYSTEM]: the phone itself (the minute, an alarm, a restart). */
enum class Source { VOICE, KEYBOARD, FORM, NOTIFICATION, WIDGET, SYSTEM }

/** Everything that reaches the engine. Each carries an id, and an id seen twice is handled once. */
sealed interface Input {
    val id: String
    val source: Source
    /** The item the person is looking at, so "delete it" or a bare "done" knows what is meant. */
    val screen: Long?

    /**
     * Heard or typed words. Also the answer to an open question. [alternatives]: the recognizer's other guesses at what was said,
     * best first; tried only when [text] means nothing the engine can act on ([Engine.chosen]).
     */
    data class Text(
        override val id: String, val text: String, override val source: Source = Source.KEYBOARD, override val screen: Long? = null,
        val alternatives: List<String> = emptyList(),
    ) : Input
    /**
     * A form or a button, which already knows its command. [origin]: where it was pressed (a notification's id), so the reply
     * goes back to the same place; the engine passes it on and never reads it.
     */
    data class Run(
        override val id: String, val command: Command, override val source: Source = Source.FORM, override val screen: Long? = null,
        val origin: String? = null,
    ) : Input
    /** The open question was closed on screen: nothing is waiting for an answer any more. */
    data class Drop(override val id: String) : Input {
        override val source get() = Source.KEYBOARD
        override val screen: Long? get() = null
    }
    /** A tapped option of the open question. */
    data class Pick(override val id: String, val index: Int, override val source: Source = Source.KEYBOARD, override val screen: Long? = null) : Input
    companion object {
        /** A fresh id for an input that happens once (a tap, a sentence). */
        fun id(): String = java.util.UUID.randomUUID().toString()
    }

    /** The minute turned. Only what reads the clock moves on. */
    data class Tick(override val id: String) : Input {
        override val source get() = Source.SYSTEM
        override val screen: Long? get() = null
    }

    /** An alarm fired for this occurrence: it rings, if it still can. */
    data class Ring(override val id: String, val item: Long, val at: Moment?) : Input {
        override val source get() = Source.SYSTEM
        override val screen: Long? get() = null
    }

    /** The phone started again; it last ran at [since]: what was missed in between is listed once. */
    data class Started(override val id: String, val since: java.time.LocalDateTime) : Input {
        override val source get() = Source.SYSTEM
        override val screen: Long? get() = null
    }

    /** Something could not be done before it reached the engine (speech, a file): said as every failure is. `missing`: the requirement that stopped it, if one did. */
    data class Fault(
        override val id: String, val failure: Failure, val missing: Requirement? = null,
        override val source: Source = Source.VOICE, override val screen: Long? = null,
    ) : Input
}

/** What a reply turns to; [Nav.after] decides how the screen follows it. */
sealed interface Focus {
    data class Day(val date: LocalDate) : Focus
    data class Asking(val question: String, val options: List<String>) : Focus
    /** A list to read; [day] is the one day it is about, if it is about one. */
    data class Reading(val title: String, val entries: List<Occurrence>, val day: java.time.LocalDate? = null) : Focus
}

/** The only buttons a notice can carry. */
sealed interface Button {
    val label: String
    data class Undo(val token: Long) : Button { override val label get() = Words.UNDO }
    data object TypeIt : Button { override val label get() = Words.TYPE_IT }
    data class SetUp(val requirement: Requirement) : Button { override val label get() = Words.SET_UP }
    data object Restore : Button { override val label get() = Words.RESTORE }
    /** Finish what is ringing, from the dock's message while the app is open. */
    data class Done(val target: Target.Id) : Button { override val label get() = Words.DONE }
}

/**
 * One line with at most one button: the type cannot hold two. [text] is for a screen that shows the result (it leaves out what
 * is in view); [full] says everything, for a surface that does not (the capture screen over the home screen).
 */
data class Notice(
    val text: String, val button: Button? = null, val full: String = text,
    /** The item it is about, as it appears in the words: the screen sets it apart. */
    val subject: String? = null,
    /** It says something could not be done, so trying again is the next thing to do. */
    val failed: Boolean = false,
) {
    /**
     * How long it stays once said: 5 seconds with a button to use; without one 4, and a second more for every three words past
     * eight, so a long line is never gone before it is read. The app adds the time to say it when spoken, and stretches it to
     * the phone's own accessibility timeout. "Undo" said or typed works after the button has gone.
     */
    val seconds: Int get() = if (button != null) BUTTON_S else PLAIN_S + (full.split(' ').size - 8).coerceAtLeast(0) / 3

    private companion object {
        const val PLAIN_S = 4
        const val BUTTON_S = 5
    }
}

/** What every surface draws. `focus` null keeps whatever is showing; `spoken` is set only when the input was spoken. */
data class Reply(val focus: Focus?, val notice: Notice?, val spoken: String?, val highlight: Long? = null)

/** Every way a command can fail. Each has exactly one wording and at most one button. */
enum class Failure {
    NOTHING_HEARD, VOICE_FAILED, NOT_UNDERSTOOD, INVALID, NOT_FOUND, NOT_REPEATING, GONE, UNDO_GONE, STORAGE_FAILED, PERMISSION_MISSING;

    fun button(source: Source, missing: Requirement?): Button? = when (this) {
        NOTHING_HEARD, VOICE_FAILED -> Button.TypeIt
        NOT_UNDERSTOOD -> if (source == Source.VOICE) Button.TypeIt else null
        PERMISSION_MISSING -> missing?.fix
        else -> null
    }
}
