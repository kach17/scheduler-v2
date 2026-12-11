package sched.engine

import sched.parser.Parser
import sched.parser.QueryScope
import sched.parser.Command as Parsed

internal val parser = Parser()

/** The one place the parser's output becomes an engine command. After this, nothing asks what kind of command it holds. */
internal fun Parsed.toCommand(): Command = when (this) {
    is Parsed.CreateAppointment -> Create(Draft(Kind.APPOINTMENT, title, at, duration?.toMinutes()?.toInt(), null, recurrence?.let { Repeat(it) }, relative = relative))
    is Parsed.CreateTask -> Create(Draft(Kind.TASK, title, at, duration?.toMinutes()?.toInt(), deadline, recurrence?.let { Repeat(it) }, part, relative))
    is Parsed.AddReminder -> Create(Draft(Kind.REMINDER, title, at, null, null, recurrence?.let { Repeat(it) }, relative = relative))
    is Parsed.Reschedule -> Move(named(target), Motion.To(at))
    is Parsed.Shift -> Move(named(target), Motion.By(minutes))
    is Parsed.Cancel -> Delete(named(target))
    is Parsed.Complete -> Complete(named(target))
    is Parsed.Skip -> Skip(named(target), date)
    is Parsed.Query -> Show(
        when (scope) { QueryScope.SCHEDULE -> View.DAY; QueryScope.PENDING_TASKS -> View.TASKS; QueryScope.NEXT -> View.NEXT },
        Span(Moment.of(range.start), Moment.of(range.end)),
    )
    Parsed.Undo -> Undo()
    is Parsed.Unknown -> Unknown(text)
    is Parsed.Open -> Statement(create?.toCommand(), said)
}

/** It names something that already exists, or asks about the plan: said while a question is open, it replaces the question. */
internal fun Parsed.isAboutExisting() = when (this) {
    is Parsed.Unknown, is Parsed.CreateTask, is Parsed.CreateAppointment, is Parsed.AddReminder -> false
    is Parsed.Open -> said.status != null || said.asks
    else -> true
}

private fun named(t: String): Target? = t.takeIf { it.isNotBlank() }?.let { Target.Named(it) }
