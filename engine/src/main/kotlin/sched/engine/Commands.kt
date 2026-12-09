package sched.engine

import sched.parser.When
import java.time.LocalDate

/** Add something new, from words or from the form. */
data class Create(val draft: Draft, val accepted: Set<String> = emptySet()) : Command {
    override fun fill(value: Any): Command = when (value) {
        is String -> copy(draft = draft.copy(title = value))
        is When -> copy(draft = draft.copy(at = draft.at.merge(value), part = if (value.time != null) null else draft.part))
        else -> this
    }

    override fun resolve(s: Snapshot, c: Context): Resolution {
        val d = draft
        if (d.title.isBlank()) return Resolution.NeedInfo(TitleSlot(), this)
        val time = d.at.time
        if (time == null && (d.kind.needsTime || d.repeat != null)) return Resolution.NeedInfo(WhenSlot(Words.askWhen(d.at.date, c)), this)

        var placedIn = d.part
        val start: Moment? = when {
            time != null -> {
                placedIn = null
                if (d.repeat != null) Moment.of(d.repeat.first(d.at.date ?: c.today, time, c.now), time)
                else Moment.of(When(d.at.date, time).toDateTime(c.now)!!)
            }
            d.at.date != null || d.part != null -> {
                var day = d.at.date ?: c.today
                if (d.at.date == null && place(s, c, day, d.part, d.minutes ?: d.kind.defaultMinutes) == null) day = day.plusDays(1)
                place(s, c, day, d.part, d.minutes ?: d.kind.defaultMinutes)
                    ?: return Resolution.NeedInfo(WhenSlot(Words.askFull(day, d.part, c)), copy(draft = d.copy(at = When(day), part = null)))
            }
            else -> null
        }
        val id = s.seq + 1
        val (item, invalid) = buildItem {
            Item(id, d.kind, d.title, start, d.minutes, d.deadline?.toDeadline(c.now)?.let(Moment::of), placedIn, d.repeat,
                remindBefore = if (d.kind == Kind.APPOINTMENT) s.settings[Setting.LEAD] else null)
        }
        if (item == null) return invalid!!
        val changes = listOf(Change(null, item))
        return settle(s, c, changes, accepted, { copy(accepted = accepted + it) }) { notes ->
            Resolution.Apply(changes, Words.added(item, notes, c), start?.date ?: c.today, id, seq = id, created = true)
        }
    }
}

/** What the form holds for an existing item. */
data class Fields(
    val kind: Kind, val title: String, val start: Moment?, val minutes: Int?, val deadline: Moment?, val repeat: Repeat?, val remindBefore: Int?,
)

/**
 * Save the form. For a repeating item whose time changed, it asks this one or all. "This one" moves only that occurrence;
 * the other fields belong to the series and change for all of it.
 */
data class Edit(val target: Target.Id, val fields: Fields, val scope: Scope? = null, val accepted: Set<String> = emptySet()) : Command {
    override fun fill(value: Any): Command = if (value is Scope) copy(scope = value) else this

    override fun resolve(s: Snapshot, c: Context): Resolution = withTarget(s, c, target) { occ, _ ->
        val item = occ.item
        val f = fields
        val moved = f.start != occ.start
        if (item.repeat != null && f.repeat != null && moved && scope == null) return@withTarget Resolution.NeedInfo(ChoiceSlot.scope(), this)
        val one = item.repeat != null && f.repeat != null && moved && scope == Scope.ONE
        val newStart = when {
            one -> item.start // the series stays; the one-off below moves this occurrence
            item.repeat != null && f.repeat != null && f.start != null && occ.start != null && item.start != null ->
                item.start + (f.start - occ.start) // all: the whole series moves by what this occurrence moved
            else -> f.start
        }
        val (edited, invalid) = buildItem {
            item.copy(kind = f.kind, title = f.title, start = newStart, minutes = f.minutes, deadline = f.deadline, repeat = f.repeat,
                remindBefore = f.remindBefore, part = if (newStart == item.start) item.part else null)
        }
        if (edited == null) return@withTarget invalid!!
        val changes = buildList {
            if (edited != item) add(Change(item, edited))
            if (one) {
                val prev = s.oneOff(item.id, occ.at!!)
                add(Change(prev, OneOff(item.id, occ.at, prev?.done, prev?.skipped ?: false, f.start)))
            }
        }
        settle(s, c, changes, accepted, { copy(accepted = accepted + it) }) { notes ->
            Resolution.Apply(changes, Words.saved(edited, notes, c), (f.start ?: newStart)?.date, item.id)
        }
    }
}

sealed interface Motion {
    /** To a moment: what it leaves out is kept ("move dentist to 4pm" keeps the day). */
    data class To(val at: When) : Motion
    /** By minutes: later when positive. */
    data class By(val minutes: Int) : Motion
}

/** Reschedule or shift. A `correction` fixes the item just created ("no, Thursday"), so it never asks which of a series. */
data class Move(
    val target: Target?, val motion: Motion, val scope: Scope? = null, val accepted: Set<String> = emptySet(), val correction: Boolean = false,
) : Command {
    override fun fill(value: Any): Command = when (value) {
        is Target -> copy(target = value)
        is When -> copy(motion = Motion.To(((motion as? Motion.To)?.at ?: When()).merge(value)))
        is Scope -> copy(scope = value)
        else -> this
    }

    override fun resolve(s: Snapshot, c: Context): Resolution = withTarget(s, c, target) { occ, dated ->
        val item = occ.item
        val old = occ.start
        val m = motion
        if (m is Motion.To && m.at.isEmpty) return@withTarget Resolution.NeedInfo(WhenSlot(Words.askMoveTo(item.title)), this)
        val new: Moment = when (m) {
            is Motion.By -> (old ?: return@withTarget Resolution.Fail(Failure.INVALID, Words.noTime(item.title))) + m.minutes
            is Motion.To -> {
                val time = m.at.time ?: old?.time
                val date = m.at.date ?: old?.date
                when {
                    time == null -> place(s, c, date!!, null, item.length)
                        ?: return@withTarget Resolution.NeedInfo(WhenSlot(Words.askFull(date, null, c)), copy(motion = Motion.To(When(date))))
                    date == null -> Moment.of(When(null, time).toDateTime(c.now)!!)
                    else -> Moment.of(date, time)
                }
            }
        }
        val repeating = item.repeat != null
        val dayNamed = dated || (m is Motion.To && m.at.date != null)
        if (repeating && scope == null && !correction && !dayNamed) return@withTarget Resolution.NeedInfo(ChoiceSlot.scope(), this)
        val one = repeating && !correction && (scope == Scope.ONE || (scope == null && dayNamed))
        val changes = when {
            !repeating -> listOf(Change(item, item.copy(start = new, part = null)))
            one -> {
                val prev = s.oneOff(item.id, occ.at!!)
                listOf(Change(prev, OneOff(item.id, occ.at, prev?.done, prev?.skipped ?: false, new)))
            }
            else -> listOf(Change(item, item.copy(start = item.start!! + (new - old!!))))
        }
        settle(s, c, changes, accepted, { copy(accepted = accepted + it) }) { notes ->
            Resolution.Apply(changes, Words.moved(item.title, new, notes, c), new.date, item.id)
        }
    }
}

/** Delete. A repeating item asks this one or all, unless the day was named. */
data class Delete(val target: Target?, val scope: Scope? = null) : Command {
    override fun fill(value: Any): Command = when (value) {
        is Target -> copy(target = value)
        is Scope -> copy(scope = value)
        else -> this
    }

    override fun resolve(s: Snapshot, c: Context): Resolution = withTarget(s, c, target) { occ, dated ->
        val item = occ.item
        if (item.repeat != null && scope == null && !dated) return@withTarget Resolution.NeedInfo(ChoiceSlot.scope(), this)
        if (item.repeat != null && (scope == Scope.ONE || (scope == null && dated))) {
            val prev = s.oneOff(item.id, occ.at!!)
            val changes = listOf(Change(prev, OneOff(item.id, occ.at, prev?.done, true, prev?.movedTo)))
            return@withTarget Resolution.Apply(changes, Words.deleted(item.title, occ.start, c), occ.start?.date)
        }
        val changes = listOf(Change(item, null)) + s.oneOffs.values.filter { it.item == item.id }.map { Change(it, null) }
        Resolution.Apply(changes, Words.deleted(item.title, null, c), occ.start?.date)
    }
}

/** Done: the item, or today's (else the next) occurrence of a series. */
data class Complete(val target: Target?) : Command {
    override fun fill(value: Any): Command = if (value is Target) copy(target = value) else this

    override fun resolve(s: Snapshot, c: Context): Resolution = withTarget(s, c, target) { occ, _ ->
        val item = occ.item
        // Said twice, "done with gym" must not tick off tomorrow's: today's done one counts.
        val doneToday = occ.start?.date != c.today && s.occurrences(Span.day(c.today)).any { it.id == item.id && it.done }
        if (occ.done || doneToday) return@withTarget Resolution.Apply(emptyList(), Words.alreadyDone(item.title))
        val change = if (item.repeat == null) Change(item, item.copy(done = c.moment)) else {
            val prev = s.oneOff(item.id, occ.at!!)
            Change(prev, OneOff(item.id, occ.at, c.moment, false, prev?.movedTo))
        }
        Resolution.Apply(listOf(change), Words.done(item.title), occ.start?.date, item.id)
    }
}

/** Leave out one occurrence of a series. `date` null: today's, else the next. */
data class Skip(val target: Target?, val date: LocalDate? = null) : Command {
    override fun fill(value: Any): Command = if (value is Target) copy(target = value) else this

    override fun resolve(s: Snapshot, c: Context): Resolution = withTarget(s, c, target, date) { occ, _ ->
        val item = occ.item
        if (item.repeat == null) return@withTarget Resolution.Fail(Failure.NOT_REPEATING, item.title)
        if (occ.skipped) return@withTarget Resolution.Apply(emptyList(), Words.alreadySkipped(item.title))
        val prev = s.oneOff(item.id, occ.at!!)
        val changes = listOf(Change(prev, OneOff(item.id, occ.at, prev?.done, true, prev?.movedTo)))
        Resolution.Apply(changes, Words.skipped(item.title, occ.start, c), occ.start?.date, item.id)
    }
}

enum class View { DAY, TASKS, NEXT }

/** A question about the plan: answered with a list to read, nothing changes. */
data class Show(val view: View, val range: Span) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution = when (view) {
        View.DAY -> s.occurrences(range).filter { !it.skipped }.let { Resolution.Show(Words.rangeTitle(range, c), it, Words.list(it, c)) }
        View.TASKS -> {
            val open = s.openTasks().map { Occurrence(it, null, null, false, false) }
            val timed = s.occurrences(range).filter { it.open && it.item.kind == Kind.TASK }
            (timed + open).let { Resolution.Show(Words.TASKS, it, Words.list(it, c)) }
        }
        View.NEXT -> Views.next(s, c).let { Resolution.Show(Words.NEXT, listOfNotNull(it), Words.next(it, c)) }
    }
}

/** Take back a change. `token` null: the latest. It works only while the rows are as that change left them. */
data class Undo(val token: Long? = null) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution {
        val entry = (if (token == null) s.undo.lastOrNull() else s.undo.firstOrNull { it.token == token })
            ?: return Resolution.Fail(Failure.UNDO_GONE)
        val inverse = entry.changes.reversed().map { it.inverse() }
        if (inverse.any { s.row(it.key) != it.before }) return Resolution.Fail(Failure.UNDO_GONE)
        val touched = inverse.firstNotNullOfOrNull { ch ->
            when (val r = ch.after ?: ch.before) { is Item -> r.id; is OneOff -> r.item; is SettingRow, null -> null }
        }
        val removed = inverse.any { it.before is Item && it.after == null }
        val item = inverse.firstNotNullOfOrNull { it.after as? Item } ?: touched?.let { s.items[it] }
        return Resolution.Apply(inverse, Words.UNDONE, item?.start?.date, touched.takeUnless { removed }, undoable = false, pop = entry.token)
    }
}

/** From a ringing reminder: ring again after the snooze length. Moves only this occurrence, and never asks. */
data class Snooze(val target: Target.Id) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution = withTarget(s, c, target) { occ, _ ->
        val item = occ.item
        val start = occ.start ?: return@withTarget Resolution.Fail(Failure.INVALID, Words.noTime(item.title))
        val until = maxOf(c.moment, alertOf(occ)) + s.settings[Setting.SNOOZE]
        val newStart = until + (item.remindBefore ?: 0)
        val change = if (item.repeat == null) Change(item, item.copy(start = newStart, part = null)) else {
            val prev = s.oneOff(item.id, occ.at!!)
            Change(prev, OneOff(item.id, occ.at, prev?.done, prev?.skipped ?: false, newStart))
        }
        if (newStart == start) return@withTarget Resolution.Apply(emptyList(), Words.snoozed(item.title, until, c))
        Resolution.Apply(listOf(change), Words.snoozed(item.title, until, c), newStart.date, item.id)
    }
}

data class Unknown(val text: String) : Command {
    override fun resolve(s: Snapshot, c: Context) = Resolution.Fail(Failure.NOT_UNDERSTOOD)
}
