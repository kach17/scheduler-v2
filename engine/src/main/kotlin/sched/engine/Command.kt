package sched.engine

import sched.parser.DayPart
import sched.parser.Relative
import sched.parser.When
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** What travels with every command. */
data class Context(
    val now: LocalDateTime,
    val source: Source = Source.KEYBOARD,
    /** The item on screen. */
    val screen: Long? = null,
    /** The item the last change touched: what "it" means. */
    val last: Long? = null,
    val clock24: Boolean = true,
    /** Requirements the phone does not meet right now. */
    val unmet: Set<Requirement> = emptySet(),
    /** What rang a moment ago: what "done" or "later" alone means. */
    val rang: Target.Id? = null,
) {
    val moment: Moment get() = Moment.of(now)
    val today: LocalDate get() = now.toLocalDate()
}

/** One of a series, or all of it. */
enum class Scope { ONE, ALL }

/** Which item a command is about: an id from a form or button, or words to match against titles. */
sealed interface Target {
    data class Id(val id: Long, val at: Moment? = null) : Target
    data class Named(val words: String) : Target
}

/**
 * Anything the person can do. Every command resolves the same way, so the engine never asks which command it holds.
 * A command is immutable: an answer or an accepted question makes a new one.
 */
interface Command {
    fun resolve(s: Snapshot, c: Context): Resolution
    /** The same command with an answer filled in. The type of the value says which slot it answers. */
    fun fill(value: Any): Command = this
}

sealed interface Resolution {
    /** Ask the slot's question; the answer fills `command`. */
    data class NeedInfo(val slot: Slot, val command: Command) : Resolution
    /** Ask yes or no; yes runs `ifYes`. */
    data class Propose(val question: String, val ifYes: Command) : Resolution
    /** Write these changes as one transaction. No changes: only say the line. */
    data class Apply(
        val changes: List<Change>,
        val line: String,
        val day: LocalDate? = null,
        val highlight: Long? = null,
        /** Highest id the changes use, when they create one. */
        val seq: Long = 0,
        val undoable: Boolean = true,
        /** The Undo entry this takes back. */
        val pop: Long? = null,
        /** It created [highlight], so a correction ("no, Thursday") may follow. */
        val created: Boolean = false,
        /** The line for a screen that shows the result (its day turned to, its block pulsing): it leaves out what is in view. */
        val seen: String? = null,
    ) : Resolution
    /** A list to read. [day]: the one day it is about, so its rows need not repeat it. */
    data class Show(val title: String, val entries: List<Occurrence>, val line: String, val day: LocalDate? = null) : Resolution
    /** Nothing to change; only this to say ("Gym is already done"). */
    data class Say(val line: String) : Resolution
    data class Fail(val failure: Failure, val detail: String = "") : Resolution
}

/** A new item as it was said or typed, before it has a place in time. */
data class Draft(
    val kind: Kind,
    val title: String,
    val at: When = When(),
    val minutes: Int? = null,
    val deadline: When? = null,
    val repeat: Repeat? = null,
    val part: DayPart? = null,
    /** "after judo": placed by another item, when one matches. */
    val relative: Relative? = null,
)

/** Runs the checks on a set of changes and turns the verdicts into a resolution. Shared by every command that places something. */
internal fun settle(
    s: Snapshot, c: Context, changes: List<Change>, accepted: Set<String>,
    accept: (String) -> Command, apply: (notes: List<String>) -> Resolution,
): Resolution {
    val p = Proposal(s, c, changes)
    val notes = ArrayList<String>()
    for (check in CHECKS) when (val v = check.check(p)) {
        Verdict.Pass -> {}
        is Verdict.Note -> notes += v.text
        is Verdict.Confirm -> if (v.code !in accepted) return Resolution.Propose(v.question, accept(v.code))
        is Verdict.Block -> return Resolution.Fail(v.failure, v.detail)
    }
    return apply(notes)
}

/** Builds an item, turning a broken invariant into the one INVALID reply instead of a crash. */
internal inline fun buildItem(make: () -> Item): Pair<Item?, Resolution.Fail?> =
    try { make() to null } catch (e: IllegalArgumentException) { null to Resolution.Fail(Failure.INVALID, e.message ?: "") }

// ---------------------------------------------------------------- finding the item a command is about

internal sealed interface Found {
    /** `dated`: the person named the day, so a repeating item means that one occurrence. */
    data class One(val occ: Occurrence, val dated: Boolean) : Found
    data class Many(val options: List<Occurrence>) : Found
    data object Missing : Found
    data class None(val words: String) : Found
    data object Gone : Found
}

internal fun find(s: Snapshot, c: Context, t: Target?, date: LocalDate? = null): Found = when (t) {
    null -> c.screen?.let { find(s, c, Target.Id(it), date) } ?: Found.Missing
    is Target.Id -> s.items[t.id]?.let { item -> Found.One(occurrence(s, c, item, t.at, date), t.at != null || date != null) } ?: Found.Gone
    is Target.Named -> {
        val ref = parser.reference(t.words, c.now, Vocabulary.yours(s))
        val day = date ?: ref.date
        val all = words(ref.words)
        val said = (all - FILLER).ifEmpty { all }
        when {
            said.isEmpty() -> if (day == null) Found.Missing else Found.None(t.words)
            said.all { it in PRONOUNS } -> (c.last ?: c.screen)?.let { find(s, c, Target.Id(it), day) } ?: Found.Missing
            else -> {
                // The one matcher (BLUEPRINT: meaning): clearly ahead acts, close asks which, too weak finds nothing. An exact tie
                // goes to what just rang, then what is on screen, then what falls on the day named. Never to what was touched last:
                // "cancel call" right after adding "call dad" still asks.
                val spoken = said.toList()
                val scored = s.items.values.map { item ->
                    val title = words(item.title)
                    occurrence(s, c, item, null, day) to Match.score(spoken, (title - FILLER).ifEmpty { title }.toList())
                }
                val prefer = listOf<(Occurrence) -> Boolean>(
                    { it.id == c.rang?.id }, { it.id == c.screen }, { day != null && it.start?.date == day },
                )
                when (val p = Match.pick(scored, prefer)) {
                    Match.Pick.None -> Found.None(t.words)
                    is Match.Pick.One -> Found.One(p.it, day != null)
                    is Match.Pick.Many -> Found.Many(p.options.sortedWith(compareBy<Occurrence> { it.start == null }.thenBy { it.start }))
                }
            }
        }
    }
}

/** Which occurrence of an item: the one named, the one on the day named, today's open one, else the next open one. */
internal fun occurrence(s: Snapshot, c: Context, item: Item, at: Moment?, date: LocalDate?): Occurrence {
    if (item.repeat == null) return Occurrence(item, item.start, item.start, item.done != null, false)
    if (at != null) {
        val o = s.oneOff(item.id, at)
        return Occurrence(item, at, o?.movedTo ?: at, o?.done != null, o?.skipped == true)
    }
    val window = if (date != null) Span.day(date) else Span.days(c.today, 62)
    val occs = s.occurrences(window).filter { it.id == item.id }
    return occs.firstOrNull { it.open && it.start!!.date == c.today }
        ?: occs.firstOrNull { it.open && it.start!! >= c.moment }
        ?: occs.firstOrNull()
        ?: Occurrence(item, item.start, item.start, false, false)
}

/** Finds the target, asking which one when it is missing or several match, then continues with the one found. */
internal inline fun Command.withTarget(
    s: Snapshot, c: Context, t: Target?, date: LocalDate? = null, then: (Occurrence, Boolean) -> Resolution,
): Resolution = when (val f = find(s, c, t, date)) {
    Found.Missing -> Resolution.NeedInfo(TargetSlot(), this)
    is Found.Many -> Resolution.NeedInfo(ChoiceSlot.which(f.options, c), this)
    is Found.None -> Resolution.Fail(Failure.NOT_FOUND, f.words)
    Found.Gone -> Resolution.Fail(Failure.GONE)
    is Found.One -> then(f.occ, f.dated)
}

// ---------------------------------------------------------------- changing occurrences

/** This one or all, for an item that repeats; null means ask. A day the person named means that one occurrence. */
internal fun scopeOf(item: Item, scope: Scope?, dayNamed: Boolean): Scope? = when {
    item.repeat == null -> Scope.ALL
    scope != null -> scope
    dayNamed -> Scope.ONE
    else -> null
}

/** What one occurrence of a series has on top of the series, as an edit keeps it. */
internal data class Marks(val done: Moment? = null, val skipped: Boolean = false, val movedTo: Moment? = null)

/** Changes one occurrence of a series, keeping what was already true of it (done, skipped or moved). */
internal fun Snapshot.mark(occ: Occurrence, edit: (Marks) -> Marks): Change {
    val prev = oneOff(occ.id, occ.at!!)
    val m = edit(prev?.let { Marks(it.done, it.skipped, it.movedTo) } ?: Marks())
    return Change(prev, OneOff(occ.id, occ.at, m.done, m.skipped, m.movedTo))
}

/** Moves one occurrence: the item itself when it does not repeat, else only this date of the series. */
/** One occurrence to `to`. [counted]: it was moved on (not corrected or snoozed), which a single item remembers. */
internal fun Snapshot.moveOne(occ: Occurrence, to: Moment, counted: Boolean = false): Change =
    if (occ.item.repeat == null) Change(occ.item, occ.item.copy(start = to, moves = occ.item.moves + if (counted) 1 else 0))
    else mark(occ) { it.copy(movedTo = to) }

/** Where a series starts once one of its occurrences has moved to `to`: all of it moves by the same amount. */
internal fun seriesStart(occ: Occurrence, to: Moment): Moment = occ.item.start!! + (to - occ.start!!)

/** The first open occurrence in `among`, other than item `id`, that takes up time inside `span`. */
internal fun firstOverlap(span: Span, id: Long, among: List<Occurrence>): Occurrence? =
    among.firstOrNull { it.id != id && it.open && it.item.kind.blocksTime && it.span!!.overlaps(span) }

// ---------------------------------------------------------------- placing flexible tasks

/**
 * Up to three ready answers to "When?", so one tap can answer it: free times that fit, by the placement rule. For today: the
 * nearest, the evening, and tomorrow morning, each with its day ("Today 11:15"). For a day already named in the question:
 * its morning, afternoon and evening, as times only (the question says the day).
 */
internal fun suggestions(s: Snapshot, c: Context, day: LocalDate?, minutes: Int): List<Pair<String, When>> {
    fun first(d: LocalDate, from: LocalTime) = Views.free(s, c, d, from).firstOrNull { it.minutes >= minutes }?.start
    val out = ArrayList<Pair<String, When>>()
    fun add(m: Moment?, withDay: Boolean) {
        if (m != null && out.none { it.second == When(m.date, m.time) }) out += (if (withDay) Words.at(m, c) else Words.time(m.time, c)) to When(m.date, m.time)
    }
    if (day == null || day == c.today) {
        add(first(c.today, LocalTime.MIDNIGHT), true)
        add(first(c.today, EVENING), true)
        add(first(c.today.plusDays(1), MORNING), true)
    } else {
        listOf(MORNING, AFTERNOON, EVENING).forEach { add(first(day, it), false) }
    }
    return out.take(3)
}

private val MORNING = LocalTime.of(9, 0)
private val AFTERNOON = LocalTime.of(14, 0)
private val EVENING = LocalTime.of(18, 0)

/**
 * Where a task with no time goes on `day`: the first free stretch long enough, inside the part of the day if one was said.
 * Placed once; it stays there.
 */
internal fun place(s: Snapshot, c: Context, day: LocalDate, part: DayPart?, minutes: Int): Moment? =
    Views.free(s, c, day, part?.from, part?.to).firstOrNull { it.minutes >= minutes }?.start
