package sched.engine

import sched.parser.Relative
import sched.parser.When
import java.time.LocalDate

/**
 * Add from words. It fills in only what speech leaves out (it asks for a title or a time, and places a task that has a day
 * but no time in the first free time), then adds it exactly as the form does.
 */
data class Create(val draft: Draft, val accepted: Set<String> = emptySet()) : Command {
    override fun fill(value: Any): Command = when (value) {
        is String -> copy(draft = draft.copy(title = value))
        is When -> copy(draft = draft.copy(at = draft.at.merge(value), part = if (value.time != null) null else draft.part))
        else -> this
    }

    override fun resolve(s: Snapshot, c: Context): Resolution {
        // "after judo": at judo's end (before: ending as it starts), when there is a judo with a time; otherwise as said.
        draft.relative?.takeIf { draft.at.time == null }?.let { r ->
            val placed = byItem(s, c, r, draft)
            return copy(draft = if (placed == null) draft.copy(relative = null) else draft.copy(title = r.title, at = When(placed.date, placed.time), part = null, relative = null)).resolve(s, c)
        }
        val d = draft
        if (d.title.isBlank()) return Resolution.NeedInfo(TitleSlot(), this)
        val time = d.at.time
        if (time == null && (d.kind.needsTime || d.repeat != null)) {
            val ready = suggestions(s, c, d.at.date, d.minutes ?: d.kind.defaultMinutes)
            return Resolution.NeedInfo(WhenSlot(Words.askWhen(d.at.date, c), ready), this)
        }
        val length = d.minutes ?: d.kind.defaultMinutes
        val start: Moment? = when {
            time != null && d.repeat != null -> Moment.of(d.repeat.first(d.at.date ?: c.today, time, c.now), time)
            time != null -> Moment.of(When(d.at.date, time).toDateTime(c.now)!!)
            d.at.date != null || d.part != null -> {
                // "this afternoon" said in the evening means tomorrow's.
                val day = d.at.date ?: c.today.let { if (place(s, c, it, d.part, length) == null) it.plusDays(1) else it }
                place(s, c, day, d.part, length)
                    ?: return Resolution.NeedInfo(WhenSlot(Words.askFull(day, d.part, c)), copy(draft = d.copy(at = When(day), part = null)))
            }
            else -> null
        }
        val deadline = d.deadline?.toDeadline(c.now)?.let(Moment::of)
        return add(s, c, accepted, { copy(accepted = accepted + it) }) { id ->
            Item(id, d.kind, d.title, start, d.minutes, deadline, d.repeat, leadFor(d.kind, null, s))
        }
    }
}

/** Where "after"/"before" another item puts a new one: that item's occurrence on the day said (else its next), at its end or so it ends as that starts. */
private fun byItem(s: Snapshot, c: Context, r: Relative, d: Draft): Moment? {
    val one = anchor(s, c, words(r.words).toList(), open = false) as? Anchor.One ?: return null
    val occ = d.at.date?.let { day -> occurrence(s, c, one.occ.item, null, day).takeIf { it.start?.date == day } ?: return null } ?: one.occ
    val span = occ.span ?: return null
    return if (r.after) span.end else span.start - (d.minutes ?: d.kind.defaultMinutes)
}

/** Add from the form: the fields are already typed, so nothing is asked except what the checks ask. */
data class New(val fields: Fields, val accepted: Set<String> = emptySet()) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution = add(s, c, accepted, { copy(accepted = accepted + it) }) { id ->
        val f = fields
        Item(id, f.kind, f.title.trim(), f.start, f.minutes, f.deadline, f.repeat, leadFor(f.kind, f.remindBefore, s))
    }
}

/** The one way an item is added: built (a broken rule is the INVALID reply), checked, applied. */
private fun add(s: Snapshot, c: Context, accepted: Set<String>, accept: (String) -> Command, make: (Long) -> Item): Resolution {
    val id = s.seq + 1
    val (item, invalid) = buildItem { make(id) }
    if (item == null) return invalid!!
    val changes = listOf(Change(null, item))
    return settle(s, c, changes, accepted, accept) { checked ->
        // Said once, plainly, as it happens: the rest of today has no room left for anything of the usual length.
        val notes = if (fills(s, c, item)) checked + Words.FULL_DAY else checked
        Resolution.Apply(changes, Words.added(item, notes, c), item.start?.date ?: c.today, id, seq = id, created = true, seen = item.start?.let { Words.added(item, notes, c, seen = true) })
    }
}

/** Today had room for a task of the usual length before `item`, and has none with it. */
private fun fills(s: Snapshot, c: Context, item: Item): Boolean {
    if (item.start?.date != c.today || !item.kind.blocksTime) return false
    fun room(snap: Snapshot) = Views.freeSlots(snap, c, c.today, Kind.TASK.defaultMinutes).isNotEmpty()
    return room(s) && !room(s.copy(items = s.items + (item.id to item)))
}

/** Appointments ring the lead time ahead unless one was set; other kinds ring at their time. */
private fun leadFor(kind: Kind, given: Int?, s: Snapshot) = given ?: if (kind == Kind.APPOINTMENT) s.settings[Setting.LEAD] else null

/** What the form holds for an item. */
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
        val to = f.start
        val moved = to != occ.start && to != null && occ.start != null && f.repeat != null && item.repeat != null
        val sc = if (moved) scopeOf(item, scope, false) ?: return@withTarget Resolution.NeedInfo(ChoiceSlot.scope(), this) else Scope.ALL
        val start = when {
            !moved -> to
            sc == Scope.ONE -> item.start
            else -> seriesStart(occ, to!!)
        }
        val (edited, invalid) = buildItem {
            item.copy(kind = f.kind, title = f.title.trim(), start = start, minutes = f.minutes, deadline = f.deadline, repeat = f.repeat,
                remindBefore = f.remindBefore)
        }
        if (edited == null) return@withTarget invalid!!
        val changes = listOfNotNull(
            Change(item, edited).takeIf { edited != item },
            s.mark(occ) { it.copy(movedTo = to) }.takeIf { moved && sc == Scope.ONE },
        )
        settle(s, c, changes, accepted, { copy(accepted = accepted + it) }) { notes ->
            Resolution.Apply(changes, Words.saved(edited, notes, c), (to ?: start)?.date, item.id, seen = edited.start?.let { Words.saved(edited, notes, c, seen = true) })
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
        if (m is Motion.To && m.at.isEmpty) return@withTarget Resolution.NeedInfo(WhenSlot(Words.askMoveTo(item.title), suggestions(s, c, null, item.length)), this)
        val to: Moment = when (m) {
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
        val sc = if (correction) Scope.ALL
            else scopeOf(item, scope, dated || (m is Motion.To && m.at.date != null)) ?: return@withTarget Resolution.NeedInfo(ChoiceSlot.scope(), this)
        val change = if (sc == Scope.ONE || item.repeat == null || old == null) s.moveOne(occ, to, counted = !correction) else Change(item, item.copy(start = seriesStart(occ, to)))
        settle(s, c, listOf(change), accepted, { copy(accepted = accepted + it) }) { notes ->
            Resolution.Apply(listOf(change), Words.moved(item.title, to, notes, c), to.date, item.id, seen = Words.moved(item.title, to, notes, c, seen = true))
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
        val sc = scopeOf(item, scope, dated) ?: return@withTarget Resolution.NeedInfo(ChoiceSlot.scope(), this)
        if (sc == Scope.ONE) return@withTarget Resolution.Apply(listOf(s.mark(occ) { it.copy(skipped = true) }), Words.deleted(item.title, occ.start, c), occ.start?.date)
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
        if (occ.done || doneToday) return@withTarget Resolution.Say(Words.alreadyDone(item.title))
        val change = if (item.repeat == null) Change(item, item.copy(done = c.moment)) else s.mark(occ) { it.copy(done = c.moment, skipped = false) }
        Resolution.Apply(listOf(change), Words.done(item.title), occ.start?.date, item.id)
    }
}

/** Leave out one occurrence of a series. `date` null: today's, else the next. */
data class Skip(val target: Target?, val date: LocalDate? = null) : Command {
    override fun fill(value: Any): Command = if (value is Target) copy(target = value) else this

    override fun resolve(s: Snapshot, c: Context): Resolution = withTarget(s, c, target, date) { occ, _ ->
        val item = occ.item
        if (item.repeat == null) return@withTarget Resolution.Fail(Failure.NOT_REPEATING, item.title)
        if (occ.skipped) return@withTarget Resolution.Say(Words.alreadySkipped(item.title))
        Resolution.Apply(listOf(s.mark(occ) { it.copy(skipped = true) }), Words.skipped(item.title, occ.start, c), occ.start?.date, item.id)
    }
}

enum class View { DAY, TASKS, NEXT }

/** A question about the plan: answered with a list to read, nothing changes. */
data class Show(val view: View, val range: Span) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution = when (view) {
        View.DAY -> s.occurrences(range).filter { !it.skipped }.let { Resolution.Show(Words.rangeTitle(range, c), it, Words.list(it, c), range.oneDay) }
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
        if (occ.start == null) return@withTarget Resolution.Fail(Failure.INVALID, Words.noTime(item.title))
        val until = maxOf(c.moment, alertOf(occ)) + SNOOZE_MINUTES
        val to = until + (item.remindBefore ?: 0)
        val changes = if (to == occ.start) emptyList() else listOf(s.moveOne(occ, to))
        Resolution.Apply(changes, Words.snoozed(item.title, until, c), to.date, item.id)
    }
}

/** Replace everything with a saved file, as one change: Undo puts back what was there. */
data class Import(val text: String) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution {
        val incoming = (Backup.read(text) ?: return Resolution.Fail(Failure.INVALID, Words.NOT_A_BACKUP)).associateBy { it.key }
        val current = (s.items.values + s.oneOffs.values + s.settingRows.values).associateBy { it.key }
        val changes = current.filterKeys { it !in incoming }.values.map { Change(it, null) } +
            incoming.values.filter { current[it.key] != it }.map { Change(current[it.key], it) }
        val items = incoming.values.filterIsInstance<Item>()
        return Resolution.Apply(changes, Words.imported(items.size), seq = items.maxOfOrNull { it.id } ?: 0)
    }
}

data class Unknown(val text: String) : Command {
    override fun resolve(s: Snapshot, c: Context) = Resolution.Fail(Failure.NOT_UNDERSTOOD)
}

/**
 * Something moved on again and again (the to-do list's Earlier, after [ToDoModel.ASK_AFTER] moves): instead of moving it once
 * more, one plain question, "Tomorrow, or let it go?". No blame in it; it breaks the loop. The answer moves it or removes it.
 */
data class Settle(val target: Target.Id, val moves: Int) : Command {
    enum class Answer { TOMORROW, LET_GO }

    override fun fill(value: Any): Command = when (value) {
        Answer.TOMORROW -> Move(target, Motion.By(Moment.DAY))
        Answer.LET_GO -> Delete(target)
        else -> this
    }

    override fun resolve(s: Snapshot, c: Context): Resolution = Resolution.NeedInfo(ChoiceSlot(Words.askSettle(moves), listOf(
        Choice(Words.TOMORROW, Answer.TOMORROW, setOf("tomorrow", "move", "later")),
        Choice(Words.LET_GO, Answer.LET_GO, setOf("let", "go", "drop", "delete", "remove", "forget")),
    )), this)
}

/** Everything in Earlier to the same time tomorrow, as one change with one Undo: a pile gets one step. */
data class MoveAll(val targets: List<Target.Id>) : Command {
    override fun resolve(s: Snapshot, c: Context): Resolution {
        val changes = targets.mapNotNull { t ->
            val item = s.items[t.id] ?: return@mapNotNull null
            val occ = occurrence(s, c, item, t.at, null)
            occ.start?.let { s.moveOne(occ, it + Moment.DAY, counted = true) }
        }
        if (changes.isEmpty()) return Resolution.Fail(Failure.GONE)
        return Resolution.Apply(changes, Words.movedAll(changes.size), c.today.plusDays(1))
    }
}
