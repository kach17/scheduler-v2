package sched.parser

import java.time.Duration
import java.time.LocalDate

enum class QueryScope { SCHEDULE, PENDING_TASKS, NEXT }

/**
 * Typed result of parsing. Knows nothing about storage, the clock or Android. What is still missing, and how an answer
 * fills it, is the engine's job: a blank title or target, or an empty moment, simply stays blank here.
 */
sealed interface Command {
    data class CreateAppointment(
        val title: String, val at: When, val duration: Duration?, val recurrence: Recurrence?, val relative: Relative? = null,
    ) : Command

    /** Flexible task (no `at`), or a task at a fixed time. Recurring tasks need a time of day. */
    data class CreateTask(
        val title: String, val duration: Duration?, val at: When, val deadline: When?, val recurrence: Recurrence?,
        /** "tomorrow morning": place inside this window instead of at a fixed time. */
        val part: DayPart? = null,
        val relative: Relative? = null,
    ) : Command

    data class AddReminder(val title: String, val at: When, val recurrence: Recurrence?, val relative: Relative? = null) : Command

    data class Reschedule(val target: String, val at: When) : Command

    data class Cancel(val target: String) : Command

    data class Complete(val target: String) : Command

    /** Skip one occurrence (recurring) or leave an item out (single). `date` null = the next one. */
    data class Skip(val target: String, val date: LocalDate?) : Command

    /** Move an existing item by an amount: positive = later, negative = earlier. */
    data class Shift(val target: String, val minutes: Int) : Command

    /**
     * A sentence no clear rule claims: the engine decides with the person's items in hand (README: items first). [create] is the
     * new item it would be if it names nothing on the list; null when it can never be one (a question, a correction).
     */
    data class Open(val create: Command?, val said: Said) : Command

    data class Query(val scope: QueryScope, val range: TimeRange) : Command
    data class Unknown(val text: String) : Command
    /** "undo", "undo that": take back the last change. */
    data object Undo : Command
}

/**
 * "after judo", "before the dentist": a time said by another item. The parser cannot see the items, so it keeps the whole
 * title and hands over the item's [words] and the [title] without the phrase; the engine places it at that item's end
 * ([after]) or so that it ends as it starts, or, finding no such item, keeps the title as said.
 */
data class Relative(val after: Boolean, val words: String, val title: String)
