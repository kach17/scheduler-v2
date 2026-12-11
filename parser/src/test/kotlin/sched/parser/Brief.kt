package sched.parser

import java.time.Duration

/** One line per parsed sentence, so a corpus is readable and diffable: `kind|title|when|deadline|length|repeat`. */
internal fun brief(c: Command): String {
    fun w(x: When?) = if (x == null || x.isEmpty) "" else listOfNotNull(x.date?.toString()?.substring(5), x.time?.toString()).joinToString(" ")
    fun d(x: Duration?) = x?.toMinutes()?.let { " ${it}m" } ?: ""
    fun r(x: Recurrence?) = x?.let { " every ${it.interval} ${it.freq.name.lowercase()}" + (if (it.weekdays.isEmpty()) "" else " " + it.weekdays.joinToString("+") { d -> d.name.take(3).lowercase() }) } ?: ""
    return when (c) {
        is Command.CreateAppointment -> "appt|${c.title}|${w(c.at)}|${d(c.duration).trim()}|${r(c.recurrence).trim()}"
        is Command.CreateTask -> "task|${c.title}|${w(c.at)}|due ${w(c.deadline)}|${d(c.duration).trim()}|${r(c.recurrence).trim()}"
        is Command.AddReminder -> "remind|${c.title}|${w(c.at)}|${r(c.recurrence).trim()}"
        is Command.Complete -> "done|${c.target}"
        is Command.Cancel -> "cancel|${c.target}"
        is Command.Reschedule -> "move|${c.target}|${w(c.at)}"
        is Command.Skip -> "skip|${c.target}|${c.date?.toString()?.substring(5) ?: ""}"
        is Command.Shift -> "shift|${c.target}|${c.minutes}"
        is Command.Query -> "query|${c.scope.name.lowercase()}"
        // A plain new thing reads as the item it would be; a report or question as what it says, for the engine to place.
        is Command.Open -> if (c.create != null && c.said.status == null && !c.said.asks) brief(c.create)
            else "said|${if (c.said.asks) "asks" else c.said.status?.name?.lowercase() ?: ""}${if (c.said.strong) "!" else ""}|${c.said.words.joinToString(" ")}|${w(c.said.at)}"
        is Command.Unknown -> "unknown"
        Command.Undo -> "undo"
    }
}
