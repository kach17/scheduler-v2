package sched.engine

import java.time.LocalDate

/** One thing the app can have open. What it was opened over is kept by [Nav], not here. */
sealed interface Mode {
    data object Day : Mode
    data object Listening : Mode
    /** The question the engine holds; its words come from the engine, which owns it. */
    data object Asking : Mode
    /** An answer to something said or typed: a list, grown from the dock. A snapshot, so a change closes it. */
    data class Reading(val list: Focus.Reading) : Mode
    /** The keyboard, in the dock; over a question it answers it. */
    data object Typing : Mode
    /** The one form, grown from the dock. */
    data object Editing : Mode
    data object Month : Mode
    data object ToDo : Mode
    data object Settings : Mode
    data object FirstRun : Mode
}

/** A way into the app from outside it: each lands in one place, decided in [Nav.arrive]. */
sealed interface Arrival {
    /** A reminder or a widget row: that item's form, on its day. */
    data class Item(val id: Long, val at: Moment?) : Arrival
    /** The widget's lead line with nothing next: today, at now. */
    data object Today : Arrival
    /** The Talk shortcut: listening. */
    data object Talk : Arrival
    /** The To do shortcut, and the notification of what was missed: the to-do list. */
    data object ToDo : Arrival
}

/**
 * Where the person is (BLUEPRINT: moving around): what is open, over what it was opened from. Every way of opening, closing,
 * answering, arriving and coming back is one function here, so each behaves the same from everywhere: closing returns to
 * what was there before, never further. The first entry is the base: the day, or first run.
 */
data class Nav(val stack: List<Mode>) {
    init { require(stack.isNotEmpty()) }
    val top: Mode get() = stack.last()
    /** What the top was opened over. */
    val under: Mode? get() = stack.getOrNull(stack.size - 2)
    /** Nothing is open over the day. */
    val atRest: Boolean get() = stack == listOf(Mode.Day)

    /** Opened from what is showing (a row's form, an answer, the keyboard): it goes on top. Already open lower down: back to it. */
    fun open(m: Mode): Nav {
        val at = stack.indexOfFirst { it::class == m::class }
        return if (at >= 0) Nav(stack.take(at) + m) else Nav(stack + m)
    }

    /** Opened from the top bar (month, to-do, settings): it takes the place of whatever is open; pressed again, it closes. */
    fun fromBar(m: Mode): Nav = if (top == m) close() else Nav(listOf(Mode.Day, m))

    /** Back, a tap outside, a sheet dragged down, Cancel: one step back. First run, closed, leaves the day. */
    fun close(): Nav = when {
        stack.size > 1 -> Nav(stack.dropLast(1))
        else -> DAY
    }

    /** The mic: listening keeps a question showing, since it answers it; over the month or the list it is the day's mic. */
    fun listen(): Nav = when (top) {
        Mode.Listening -> this
        Mode.Day, Mode.Asking -> Nav(stack + Mode.Listening)
        else -> Nav(listOf(Mode.Day, Mode.Listening))
    }

    /** The same place without [m] (a form that could not come back). */
    fun without(m: Mode): Nav = Nav(stack.filter { it != m }.ifEmpty { listOf(Mode.Day) })

    /** Listening ended: its reply has landed, or nothing was said. */
    fun heard(): Nav = if (top == Mode.Listening) close() else this

    /**
     * Where a reply moves it. Returns the day to turn to, only when the day itself is what shows the result: a list or
     * settings stays where it is, so a step taken in it never moves the person somewhere else.
     * [holdsQuestion]: the engine still holds a question after this reply.
     */
    fun after(reply: Reply, holdsQuestion: Boolean): Pair<Nav, LocalDate?> {
        var n = heard()
        // First what is over: an answered question goes with what answered it, and a change makes an answer list out of date.
        if (!holdsQuestion) n = n.withoutQuestion()
        if (reply.notice?.button is Button.Undo) n = n.withoutReading()
        when (val f = reply.focus) {
            // Asked while typing: the keyboard stays, over the question it now answers.
            is Focus.Asking -> {
                val typing = n.top == Mode.Typing
                n = Nav(n.finishedInput().withoutQuestion().stack + Mode.Asking + listOfNotNull(Mode.Typing.takeIf { typing }))
            }
            is Focus.Reading -> n = Nav(n.finishedInput().withoutReading().stack + Mode.Reading(f))
            is Focus.Day -> n = n.finishedInput()
            null -> {}
        }
        val turn = (reply.focus as? Focus.Day)?.date?.takeIf { n.top == Mode.Day }
        return n to turn
    }

    /** Where a way in from outside lands; null: it stays put. Never over first run, and only an item's own form over a form. */
    fun arrive(a: Arrival): Nav? = when {
        stack.first() == Mode.FirstRun -> null
        a is Arrival.Item -> Nav(listOf(Mode.Day, Mode.Editing))
        top == Mode.Editing -> null
        a == Arrival.Today -> DAY
        a == Arrival.Talk -> Nav(listOf(Mode.Day, Mode.Listening))
        else -> Nav(listOf(Mode.Day, Mode.ToDo))
    }

    /**
     * Back after a while away (a new day, or [STALE_MINUTES]): it is today again, at now. What is passing (a list, a question,
     * the month) is let go; a form being filled in, settings and first run are kept, as places the person chose to be.
     */
    fun resume(): Nav = when {
        stack.first() == Mode.FirstRun -> this
        top == Mode.Editing || top == Mode.Settings -> Nav(listOf(Mode.Day, top))
        else -> DAY
    }

    /** The question and what was answering it (the keyboard, listening) go: it was answered, dropped or let go. */
    private fun withoutQuestion(): Nav = cutAt { it == Mode.Asking }
    private fun withoutReading(): Nav = cutAt { it is Mode.Reading }
    /** The keyboard and listening, done once what they sent has its reply. */
    private fun finishedInput(): Nav = if (top == Mode.Typing || top == Mode.Listening) close().finishedInput() else this
    private fun cutAt(which: (Mode) -> Boolean): Nav {
        val at = stack.indexOfFirst(which)
        return if (at > 0) Nav(stack.take(at)) else this
    }

    /**
     * Kept across Android closing the app (BLUEPRINT: surviving): where you were, by name. What may be stale when it comes
     * back (listening, the question, an answer list) is left out.
     */
    fun saved(): String = stack.mapNotNull { SAVED.entries.firstOrNull { e -> e.value == it }?.key }.joinToString(",")

    companion object {
        private val SAVED = mapOf(
            "day" to Mode.Day, "typing" to Mode.Typing, "editing" to Mode.Editing, "month" to Mode.Month, "todo" to Mode.ToDo,
            "settings" to Mode.Settings, "firstRun" to Mode.FirstRun,
        )

        /** A place kept by [saved]; null if it cannot be read or does not start at a base. */
        fun restore(s: String): Nav? {
            val modes = s.split(",").map { SAVED[it] ?: return null }
            return modes.takeIf { it.isNotEmpty() && (it.first() == Mode.Day || it.first() == Mode.FirstRun) }?.let(::Nav)
        }

        val DAY = Nav(listOf(Mode.Day))
        val FIRST_RUN = Nav(listOf(Mode.FirstRun))
        /** Away this long, the app comes back at today and now. */
        const val STALE_MINUTES = 30L
    }
}
